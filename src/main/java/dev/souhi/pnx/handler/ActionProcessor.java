package dev.souhi.pnx.handler;

import dev.souhi.pnx.protocol.ActionPacket;
import dev.souhi.pnx.protocol.PlayerActionResultsPacket;
import dev.souhi.pnx.protocol.PlayerActionResultsPacket.ActionResult;
import dev.souhi.pnx.protocol.PlayerActionResultsPacket.ResultStatus;
import dev.souhi.pnx.protocol.action.Action;
import dev.souhi.pnx.protocol.action.AttackAction;
import dev.souhi.pnx.protocol.action.Hand;
import dev.souhi.pnx.protocol.action.HandAction;
import dev.souhi.pnx.protocol.action.HotbarAction;
import dev.souhi.pnx.protocol.action.InteractBlockAction;
import dev.souhi.pnx.protocol.action.InteractEntityAction;
import dev.souhi.pnx.protocol.action.ReleaseItemAction;
import dev.souhi.pnx.protocol.action.UseItemAction;
import dev.souhi.pnx.session.BackendSession;
import dev.souhi.pnx.session.SessionRegistry;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.HandSlot;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemReleaseActionType;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUseActionType;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUseClientCooldownState;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUseOnActorActionType;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUsePredictedResult;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUseTriggerType;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.data.InventoryTransactionData;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.data.ItemReleaseInventoryTransaction;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.data.ItemUseInventoryTransaction;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.data.ItemUseOnActorInventoryTransaction;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.powernukkitx.Player;
import org.powernukkitx.PlayerHandle;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.player.PlayerInteractEvent;
import org.powernukkitx.event.server.PacketHandleEvent;
import org.powernukkitx.event.server.PacketReceiveEvent;
import org.powernukkitx.item.Item;
import org.powernukkitx.item.ItemFireworkRocket;
import org.powernukkitx.math.BlockFace;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.plugin.Plugin;

/** Converts validated Souhi actions to PNX packet types and runs them through its player queue. */
public final class ActionProcessor implements Listener {
    private final Plugin plugin;
    private final SessionRegistry sessions;

    public ActionProcessor(Plugin plugin, SessionRegistry sessions) {
        this.plugin = plugin;
        this.sessions = sessions;
    }

    public void process(Player player, BackendSession session, ActionPacket packet) {
        ResultStatus status;
        if (!session.acceptActionId(packet.actionId)) {
            status = ResultStatus.REJECTED;
        } else if (session.transitionPending()
                || !session.matchesWorld(packet.transitionId, player.getLevel().getId())) {
            status = ResultStatus.STALE;
        } else if (!player.spawned || !player.isAlive() || player.isSpectator()) {
            status = ResultStatus.REJECTED;
        } else {
            status = dispatch(player, session, packet);
        }
        if (status != ResultStatus.PROCESSED) finish(player, session, packet, status);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCancelledReceive(PacketReceiveEvent event) {
        if (!event.isCancelled()
                || !(event.getPacket() instanceof InventoryTransactionPacket transaction)) return;
        Player player = event.getPlayer();
        if (player == null) return;
        BackendSession session = sessions.get(player);
        if (session == null) return;
        ActionPacket action = session.take(transaction);
        if (action != null) finish(player, session, action, ResultStatus.REJECTED);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void checkWorld(PacketHandleEvent event) {
        if (!(event.getPacket() instanceof InventoryTransactionPacket transaction)) return;
        Player player = event.getPlayer();
        BackendSession session = sessions.get(player);
        if (session == null) return;
        ActionPacket action = session.pending(transaction);
        if (action == null) return;
        if (session.transitionPending()
                || !session.matchesWorld(action.transitionId, player.getLevel().getId())
                || !player.isAlive()
                || player.isSpectator()) event.setCancelled();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onNativeTransaction(PacketHandleEvent event) {
        if (!(event.getPacket() instanceof InventoryTransactionPacket transaction)) return;
        Player player = event.getPlayer();
        BackendSession session = sessions.get(player);
        if (session == null) return;
        ActionPacket action = session.take(transaction);
        if (action == null) return;
        // PNX runs the handler immediately after this event. Report dispatch, never assumed
        // success.
        plugin.getServer()
                .getScheduler()
                .scheduleTask(
                        plugin,
                        () -> {
                            if (!player.isOnline() || sessions.get(player) != session) return;
                            ResultStatus status =
                                    event.isCancelled()
                                            ? ResultStatus.REJECTED
                                            : ResultStatus.PROCESSED;
                            if (!session.matchesWorld(
                                    action.transitionId, player.getLevel().getId()))
                                status = ResultStatus.STALE;
                            finish(player, session, action, status);
                        });
    }

    private void finish(
            Player player, BackendSession session, ActionPacket packet, ResultStatus status) {
        if (status == ResultStatus.REJECTED || status == ResultStatus.STALE) {
            if (packet.action instanceof HotbarAction
                    && session.matchesWorld(packet.transitionId, player.getLevel().getId())) {
                player.getInventory().sendHeldItem(player);
            } else if (status == ResultStatus.REJECTED
                    && packet.action instanceof InteractBlockAction) {
                // For a rejected placement the proxy restores blocks only.
                player.syncInventory();
            }
        }
        PlayerActionResultsPacket result = new PlayerActionResultsPacket();
        result.results.add(new ActionResult(packet.actionId, packet.transitionId, status));
        player.sendPacket(result);
    }

    private ResultStatus dispatch(Player player, BackendSession session, ActionPacket packet) {
        Action action = packet.action;
        if (action instanceof HotbarAction hotbar) {
            return player.getInventory().isHotbarSlot(hotbar.slot())
                            && player.getInventory().equipItem(hotbar.slot())
                    ? ResultStatus.APPLIED
                    : ResultStatus.REJECTED;
        }
        if (!(action instanceof HandAction held)) return ResultStatus.REJECTED;
        int slot = resolveSlot(held, player.getInventory().getHeldItemIndex());
        if (!player.getInventory().isHotbarSlot(slot)) return ResultStatus.REJECTED;
        if (held.hand() == Hand.OFF_HAND) {
            // PNX's InventoryTransactionHandler always reads getItemInMainHand, even for OFFHAND.
            if (action instanceof InteractBlockAction block)
                return placeOffhand(player, block, slot);
            if (action instanceof UseItemAction use
                    && finite(use.playerPosition())
                    && finite(use.clickPosition())) return useOffhandRocket(player);
            return ResultStatus.REJECTED;
        }
        if (held.hand() != Hand.MAIN_HAND || !validAction(player, held))
            return ResultStatus.REJECTED;
        if (player.getInventory().getHeldItemIndex() != slot
                && !player.getInventory().equipItem(slot)) {
            player.getInventory().sendHeldItem(player);
            return ResultStatus.REJECTED;
        }
        if (!session.matchesWorld(packet.transitionId, player.getLevel().getId()))
            return ResultStatus.STALE;
        Item item = player.getInventory().getItemInMainHand();
        if (action instanceof AttackAction attack) {
            return actorUse(
                    player,
                    session,
                    packet,
                    attack.runtimeEntityId(),
                    slot,
                    item,
                    ItemUseOnActorActionType.ATTACK,
                    ResyncProcessor.position(player));
        }
        if (action instanceof InteractEntityAction interact) {
            return actorUse(
                    player,
                    session,
                    packet,
                    interact.runtimeEntityId(),
                    slot,
                    item,
                    ItemUseOnActorActionType.INTERACT,
                    interact.clickPosition());
        }
        if (action instanceof UseItemAction use) {
            ItemUseInventoryTransaction data = new ItemUseInventoryTransaction();
            data.setActionType(ItemUseActionType.USE);
            data.setTriggerType(ItemUseTriggerType.PLAYER_INPUT);
            data.setPosition(Vector3i.ZERO);
            data.setFace(0);
            data.setSlot(slot);
            data.setHand(HandSlot.MAINHAND);
            data.setItem(item.toNetwork());
            data.setFromPosition(use.playerPosition());
            data.setClickPosition(use.clickPosition());
            data.setClientInteractPrediction(ItemUsePredictedResult.FAILURE);
            data.setClientCooldownState(ItemUseClientCooldownState.OFF);
            return submit(player, session, packet, data);
        }
        if (action instanceof InteractBlockAction block) {
            return submit(player, session, packet, blockTransaction(block, slot, item));
        }
        if (action instanceof ReleaseItemAction release) {
            ItemReleaseInventoryTransaction data = new ItemReleaseInventoryTransaction();
            data.setActionType(ItemReleaseActionType.RELEASE);
            data.setSlot(slot);
            data.setHand(HandSlot.MAINHAND);
            data.setItem(item.toNetwork());
            data.setFromPosition(release.headPosition());
            return submit(player, session, packet, data);
        }
        return ResultStatus.REJECTED;
    }

    private boolean validAction(Player player, HandAction action) {
        return switch (action) {
            case AttackAction attack ->
                    player.getLevel().getEntity(attack.runtimeEntityId()) != null;
            case InteractEntityAction interact ->
                    finite(interact.clickPosition())
                            && player.getLevel().getEntity(interact.runtimeEntityId()) != null;
            case UseItemAction use -> finite(use.playerPosition()) && finite(use.clickPosition());
            case InteractBlockAction block -> validBlock(player, block);
            case ReleaseItemAction release ->
                    finite(release.headPosition())
                            && release.actionType() == ItemReleaseActionType.RELEASE.ordinal();
        };
    }

    static int resolveSlot(HandAction action, int selected) {
        return action.hand() == Hand.OFF_HAND || action.hotbarSlot() == -1
                ? selected
                : action.hotbarSlot();
    }

    static boolean finite(Vector3f value) {
        return value != null
                && Float.isFinite(value.getX())
                && Float.isFinite(value.getY())
                && Float.isFinite(value.getZ());
    }

    private boolean validBlock(Player player, InteractBlockAction use) {
        return player.getLevel().isYInRange(use.blockPosition().getY())
                && use.blockFace() >= 0
                && use.blockFace() <= 5
                && finite(use.clickPosition())
                && finite(use.playerPosition())
                && use.predictedResult() >= 0
                && use.predictedResult() < ItemUsePredictedResult.values().length
                && player.getLevel()
                                .getChunkIfLoaded(
                                        use.blockPosition().getX() >> 4,
                                        use.blockPosition().getZ() >> 4)
                        != null;
    }

    private ItemUseInventoryTransaction blockTransaction(
            InteractBlockAction use, int slot, Item item) {
        ItemUseInventoryTransaction data = new ItemUseInventoryTransaction();
        data.setActionType(ItemUseActionType.PLACE);
        data.setTriggerType(ItemUseTriggerType.PLAYER_INPUT);
        data.setPosition(use.blockPosition());
        data.setFace(use.blockFace());
        data.setSlot(slot);
        data.setHand(use.hand() == Hand.OFF_HAND ? HandSlot.OFFHAND : HandSlot.MAINHAND);
        data.setItem(item.toNetwork());
        data.setFromPosition(use.playerPosition());
        data.setClickPosition(use.clickPosition());
        data.setClientInteractPrediction(ItemUsePredictedResult.values()[use.predictedResult()]);
        data.setClientCooldownState(ItemUseClientCooldownState.OFF);
        return data;
    }

    private ResultStatus placeOffhand(Player player, InteractBlockAction block, int slot) {
        if (!validBlock(player, block)) return ResultStatus.REJECTED;
        Vector3i pos = block.blockPosition();
        Vector3 target = new Vector3(pos.getX(), pos.getY(), pos.getZ());
        if (!player.canInteract(target.add(0.5, 0.5, 0.5), player.isCreative() ? 13 : 7))
            return ResultStatus.REJECTED;
        Item before = player.getInventory().getItemInOffhand();
        if (before.isNull() || !before.canBePlaced()) return ResultStatus.REJECTED;
        Item after =
                player.getLevel()
                        .useItemOn(
                                target,
                                before.clone(),
                                BlockFace.fromIndex(block.blockFace()),
                                blockTransaction(block, slot, before),
                                player);
        return commitOffhand(player, before, after);
    }

    private ResultStatus useOffhandRocket(Player player) {
        Item before = player.getInventory().getItemInOffhand();
        if (!(before instanceof ItemFireworkRocket) || before.isNull())
            return ResultStatus.REJECTED;
        Vector3 direction = player.getDirectionVector();
        var event =
                new PlayerInteractEvent(
                        player,
                        before.clone(),
                        direction,
                        BlockFace.DOWN,
                        PlayerInteractEvent.Action.RIGHT_CLICK_AIR);
        player.getServer().getPluginManager().callEvent(event);
        if (event.isCancelled() || !before.equalsExact(player.getInventory().getItemInOffhand()))
            return ResultStatus.REJECTED;
        Item after = before.clone();
        if (!after.onClickAir(player, direction)) return ResultStatus.REJECTED;
        return commitOffhand(player, before, after);
    }

    private ResultStatus commitOffhand(Player player, Item before, Item after) {
        if (after == null) return ResultStatus.REJECTED;
        if (player.isCreative() || before.equalsExact(after)) return ResultStatus.APPLIED;
        // A plugin may have replaced the stack during the interaction.
        if (!before.equalsExact(player.getInventory().getItemInOffhand())
                || !player.getInventory().setItemInOffhand(after)) return ResultStatus.REJECTED;
        return ResultStatus.APPLIED;
    }

    private ResultStatus actorUse(
            Player player,
            BackendSession session,
            ActionPacket packet,
            long targetId,
            int slot,
            Item item,
            ItemUseOnActorActionType type,
            Vector3f hit) {
        ItemUseOnActorInventoryTransaction data = new ItemUseOnActorInventoryTransaction();
        data.setRuntimeId(targetId);
        data.setActionType(type);
        data.setSlot(slot);
        data.setHand(HandSlot.MAINHAND);
        data.setItem(item.toNetwork());
        data.setFromPosition(ResyncProcessor.position(player));
        data.setHitPosition(hit);
        return submit(player, session, packet, data);
    }

    private ResultStatus submit(
            Player player,
            BackendSession session,
            ActionPacket action,
            InventoryTransactionData data) {
        InventoryTransactionPacket packet = new InventoryTransactionPacket();
        packet.setTransaction(data);
        session.track(packet, action);
        new PlayerHandle(player).handlePacket(packet);
        return ResultStatus.PROCESSED;
    }
}
