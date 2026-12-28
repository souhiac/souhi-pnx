package dev.souhi.pnx.session;

import dev.souhi.pnx.protocol.ActionPacket;
import dev.souhi.pnx.protocol.PermissionPacket;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.powernukkitx.Player;
import org.powernukkitx.permission.PermissionAttachment;

/** Owns backend state for one online player; packet handlers remain stateless. */
public final class BackendSession {
    private final UUID playerId;
    private final CommandPermissions commandPermissions = new CommandPermissions();
    private final ConcurrentMap<String, PermissionAttachment> permissionAttachments =
            new ConcurrentHashMap<>();
    private long lastActionId;
    private final IdentityHashMap<InventoryTransactionPacket, ActionPacket> transactions =
            new IdentityHashMap<>();
    private volatile long transitionId;
    private int levelId;
    private boolean transitionPending;
    private long announcedAt;
    private Vector3f lastSnapshot;

    public BackendSession(Player player) {
        this(player.getUniqueId(), player.getLevel().getId());
    }

    BackendSession(UUID playerId, int levelId) {
        this.playerId = playerId;
        this.levelId = levelId;
    }

    public long transitionId() {
        return transitionId;
    }

    public boolean inLevel(int currentLevelId) {
        return levelId == currentLevelId;
    }

    public boolean transitionPending() {
        return transitionPending;
    }

    // A transfer can end the proxy's wait before PNX drains the old native packet.
    public void track(InventoryTransactionPacket transaction, ActionPacket action) {
        transactions.put(transaction, action);
    }

    public ActionPacket pending(InventoryTransactionPacket packet) {
        return transactions.get(packet);
    }

    public ActionPacket take(InventoryTransactionPacket packet) {
        return transactions.remove(packet);
    }

    public boolean acceptActionId(long id) {
        if (id <= lastActionId) return false;
        lastActionId = id;
        return true;
    }

    public void announced(int currentLevelId, long now) {
        levelId = currentLevelId;
        transitionId++;
        transitionPending = true;
        announcedAt = now;
        lastSnapshot = null;
    }

    public boolean expired(long now) {
        return transitionPending && now - announcedAt >= 20_000_000_000L;
    }

    public boolean matchesWorld(long id, int currentLevelId) {
        return id == transitionId && inLevel(currentLevelId);
    }

    public boolean completeTransition(long id, int currentLevelId) {
        if (!transitionPending || !matchesWorld(id, currentLevelId)) return false;
        transitionPending = false;
        return true;
    }

    public boolean shouldPublish(Vector3f current, boolean force) {
        if (transitionPending || (!force && current.equals(lastSnapshot))) return false;
        lastSnapshot = current;
        return true;
    }

    public void publishPermissions(Player player, List<String> names) {
        PermissionPacket update =
                commandPermissions.update(
                        playerId, names, player::hasPermission, player::isPermissionSet);
        if (update != null && player.sendPacketImmediately(update)) commandPermissions.sent(update);
    }

    public void updatePermissions(
            Player player, PermissionPacket packet, org.powernukkitx.plugin.Plugin plugin) {
        if (!packet.uuid.equals(playerId.toString())) return;
        switch (packet.type) {
            case UPDATE -> {
                removePermissionAttachment(player, packet.uuid);
                PermissionAttachment attachment = player.addAttachment(plugin);
                packet.permissions.forEach(
                        permission -> attachment.setPermission(permission, true));
                permissionAttachments.put(packet.uuid, attachment);
            }
            case ADD -> {
                PermissionAttachment attachment =
                        permissionAttachments.computeIfAbsent(
                                packet.uuid, ignored -> player.addAttachment(plugin));
                packet.permissions.forEach(
                        permission -> attachment.setPermission(permission, true));
            }
            case REMOVE -> {
                PermissionAttachment attachment = permissionAttachments.get(packet.uuid);
                if (attachment != null)
                    packet.permissions.forEach(
                            permission -> attachment.setPermission(permission, false));
            }
        }
    }

    public void clear(Player player) {
        permissionAttachments.values().forEach(player::removeAttachment);
        permissionAttachments.clear();
        transactions.clear();
        transitionPending = false;
    }

    private void removePermissionAttachment(Player player, String key) {
        PermissionAttachment old = permissionAttachments.remove(key);
        if (old != null) player.removeAttachment(old);
    }
}
