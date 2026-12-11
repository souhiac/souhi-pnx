package dev.souhi.pnx.handler;

import dev.souhi.pnx.protocol.ActionPacket;
import dev.souhi.pnx.protocol.PlayerActionResultsPacket;
import dev.souhi.pnx.protocol.PlayerActionResultsPacket.ActionResult;
import dev.souhi.pnx.protocol.PlayerActionResultsPacket.ResultStatus;
import dev.souhi.pnx.protocol.action.Action;
import dev.souhi.pnx.protocol.action.AttackAction;
import dev.souhi.pnx.protocol.action.Hand;
import dev.souhi.pnx.protocol.action.HotbarAction;
import dev.souhi.pnx.protocol.action.InteractBlockAction;
import dev.souhi.pnx.protocol.action.InteractEntityAction;
import dev.souhi.pnx.protocol.action.ReleaseItemAction;
import dev.souhi.pnx.protocol.action.UseItemAction;
import dev.souhi.pnx.session.BackendSession;
import dev.souhi.pnx.session.SessionRegistry;
import java.util.ArrayList;
import java.util.List;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.HandSlot;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerId;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemReleaseActionType;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUseActionType;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUseClientCooldownState;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUseOnActorActionType;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUsePredictedResult;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUseTriggerType;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.data.ItemReleaseInventoryTransaction;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.data.ItemUseInventoryTransaction;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.data.ItemUseOnActorInventoryTransaction;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerHotbarPacket;
import org.powernukkitx.Player;
import org.powernukkitx.PlayerHandle;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.item.Item;
import org.powernukkitx.plugin.Plugin;
import org.powernukkitx.scheduler.ServerScheduler;

/** Converts validated Souhi actions to PNX packet types and runs them through its player queue. */
public final class ActionProcessor {
    private final Plugin plugin;
    private final SessionRegistry sessions;

    public ActionProcessor(Plugin plugin, SessionRegistry sessions) {
        this.plugin = plugin;
        this.sessions = sessions;
    }

    public void enqueue(Player player, ActionPacket packet) {
        BackendSession session = sessions.getOrCreate(player);
        session.enqueueAction(packet);
        player.getServer().getScheduler().scheduleTask(plugin, () -> drain(player, session));
    }

    private void drain(Player player, BackendSession session) {
        List<ActionResult> results = new ArrayList<>();
        ActionPacket action;
        while ((action = session.pollAction()) != null) {
            ResultStatus status;
            if (session.isStaleAction(action)) {
                status = ResultStatus.STALE;
            } else {
                status = process(player, action.action);
            }
            results.add(new ActionResult(action.actionId, action.transitionId, status));
            if (results.size() == PlayerActionResultsPacket.MAX_RESULTS) {
                sendResultsLater(player, results);
                results = new ArrayList<>();
            }
        }
        if (!results.isEmpty()) sendResultsLater(player, results);
    }

    private ResultStatus process(Player player, Action action) {
        if (action == null) return ResultStatus.REJECTED;
        if (action instanceof HotbarAction hotbar) {
            if (!player.getInventory().isHotbarSlot(hotbar.slot())) return ResultStatus.REJECTED;
            PlayerHotbarPacket packet = new PlayerHotbarPacket();
            packet.setSelectedSlot(hotbar.slot());
            packet.setContainerID(ContainerId.INVENTORY);
            packet.setShouldSelectSlot(true);
            enqueueNative(player, packet);
            return ResultStatus.APPLIED;
        }
        if (action instanceof AttackAction attack) {
            if (!validMainHand(player, attack.hotbarSlot(), attack.hand()))
                return ResultStatus.REJECTED;
            Entity target = player.getLevel().getEntity(attack.runtimeEntityId());
            if (target == null) return ResultStatus.REJECTED;
            return enqueueActorUse(
                    player,
                    attack.runtimeEntityId(),
                    attack.hotbarSlot(),
                    ItemUseOnActorActionType.ATTACK,
                    serverPosition(player),
                    targetPosition(target));
        }
        if (action instanceof InteractEntityAction interact) {
            if (!validMainHand(player, interact.hotbarSlot(), interact.hand()))
                return ResultStatus.REJECTED;
            Entity target = player.getLevel().getEntity(interact.runtimeEntityId());
            if (target == null) return ResultStatus.REJECTED;
            return enqueueActorUse(
                    player,
                    interact.runtimeEntityId(),
                    interact.hotbarSlot(),
                    ItemUseOnActorActionType.INTERACT,
                    serverPosition(player),
                    targetPosition(target));
        }
        if (action instanceof UseItemAction use) {
            if (!validMainHand(player, use.hotbarSlot(), use.hand())) return ResultStatus.REJECTED;
            ItemUseInventoryTransaction data = new ItemUseInventoryTransaction();
            data.setActionType(ItemUseActionType.USE);
            data.setTriggerType(ItemUseTriggerType.PLAYER_INPUT);
            data.setPosition(Vector3i.ZERO);
            data.setFace(0);
            data.setSlot(use.hotbarSlot());
            data.setHand(HandSlot.MAINHAND);
            data.setItem(player.getInventory().getItem(use.hotbarSlot()).toNetwork());
            data.setFromPosition(serverPosition(player));
            data.setClickPosition(serverPosition(player));
            data.setClientInteractPrediction(ItemUsePredictedResult.FAILURE);
            data.setClientCooldownState(ItemUseClientCooldownState.OFF);
            enqueueTransaction(player, data);
            return ResultStatus.PROCESSED;
        }
        if (action instanceof InteractBlockAction use) {
            if (!validMainHand(player, use.hotbarSlot(), use.hand())) return ResultStatus.REJECTED;
            if (player.getLevel()
                            .getChunkIfLoaded(
                                    use.blockPosition().getX() >> 4,
                                    use.blockPosition().getZ() >> 4)
                    == null) return ResultStatus.REJECTED;
            Vector3f contact = faceCenter(use.blockPosition(), use.blockFace());
            if (contact == null) return ResultStatus.REJECTED;
            ItemUseInventoryTransaction data = new ItemUseInventoryTransaction();
            data.setActionType(ItemUseActionType.PLACE);
            data.setTriggerType(ItemUseTriggerType.PLAYER_INPUT);
            data.setPosition(use.blockPosition());
            data.setFace(use.blockFace());
            data.setSlot(use.hotbarSlot());
            data.setHand(HandSlot.MAINHAND);
            data.setItem(player.getInventory().getItem(use.hotbarSlot()).toNetwork());
            data.setFromPosition(serverPosition(player));
            data.setClickPosition(contact);
            data.setClientInteractPrediction(ItemUsePredictedResult.FAILURE);
            data.setClientCooldownState(ItemUseClientCooldownState.OFF);
            enqueueTransaction(player, data);
            return ResultStatus.PROCESSED;
        }
        if (action instanceof ReleaseItemAction release) {
            if (!validMainHand(player, release.hotbarSlot(), release.hand()))
                return ResultStatus.REJECTED;
            ItemReleaseActionType type = ItemReleaseActionType.from(release.actionType());
            if (type == null) return ResultStatus.REJECTED;
            ItemReleaseInventoryTransaction data = new ItemReleaseInventoryTransaction();
            data.setActionType(type);
            data.setSlot(release.hotbarSlot());
            data.setHand(HandSlot.MAINHAND);
            data.setItem(player.getInventory().getItem(release.hotbarSlot()).toNetwork());
            data.setFromPosition(serverPosition(player));
            InventoryTransactionPacket packet = new InventoryTransactionPacket();
            packet.setTransaction(data);
            enqueueNative(player, packet);
            return ResultStatus.PROCESSED;
        }
        return ResultStatus.REJECTED;
    }

    private ResultStatus enqueueActorUse(
            Player player,
            long targetId,
            int slot,
            ItemUseOnActorActionType type,
            Vector3f from,
            Vector3f hit) {
        Item item = player.getInventory().getItem(slot);
        ItemUseOnActorInventoryTransaction data = new ItemUseOnActorInventoryTransaction();
        data.setRuntimeId(targetId);
        data.setActionType(type);
        data.setSlot(slot);
        data.setHand(HandSlot.MAINHAND);
        data.setItem(item.toNetwork());
        data.setFromPosition(from);
        data.setHitPosition(hit);
        InventoryTransactionPacket packet = new InventoryTransactionPacket();
        packet.setTransaction(data);
        enqueueNative(player, packet);
        return ResultStatus.PROCESSED;
    }

    private static boolean validMainHand(Player player, int slot, Hand hand) {
        return hand == Hand.MAIN_HAND && player.getInventory().isHotbarSlot(slot);
    }

    private static Vector3f serverPosition(Player player) {
        return Vector3f.from((float) player.getX(), (float) player.getY(), (float) player.getZ());
    }

    private static Vector3f targetPosition(Entity target) {
        return Vector3f.from((float) target.getX(), (float) target.getY(), (float) target.getZ());
    }

    private static Vector3f faceCenter(Vector3i position, int face) {
        float x = position.getX() + 0.5f;
        float y = position.getY() + 0.5f;
        float z = position.getZ() + 0.5f;
        return switch (face) {
            case 0 -> Vector3f.from(x, position.getY(), z);
            case 1 -> Vector3f.from(x, position.getY() + 1, z);
            case 2 -> Vector3f.from(x, y, position.getZ());
            case 3 -> Vector3f.from(x, y, position.getZ() + 1);
            case 4 -> Vector3f.from(position.getX(), y, z);
            case 5 -> Vector3f.from(position.getX() + 1, y, z);
            default -> null;
        };
    }

    private void enqueueTransaction(
            Player player,
            org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.data
                            .InventoryTransactionData
                    data) {
        InventoryTransactionPacket packet = new InventoryTransactionPacket();
        packet.setTransaction(data);
        enqueueNative(player, packet);
    }

    private void enqueueNative(Player player, BedrockPacket packet) {
        new PlayerHandle(player).handlePacket(packet);
    }

    private void sendResultsLater(Player player, List<ActionResult> results) {
        List<ActionResult> batch = List.copyOf(results);
        ServerScheduler scheduler = player.getServer().getScheduler();
        scheduler.scheduleDelayedTask(
                plugin,
                () -> {
                    if (!player.isOnline()) return;
                    PlayerActionResultsPacket packet = new PlayerActionResultsPacket();
                    packet.results.addAll(batch);
                    player.sendPacket(packet);
                },
                2);
    }
}
