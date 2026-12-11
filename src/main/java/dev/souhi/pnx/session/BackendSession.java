package dev.souhi.pnx.session;

import dev.souhi.pnx.protocol.ActionPacket;
import dev.souhi.pnx.protocol.PermissionPacket;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.powernukkitx.Player;
import org.powernukkitx.permission.PermissionAttachment;

/** Owns backend state for one online player; packet handlers remain stateless. */
public final class BackendSession {
    private final UUID playerId;
    private final ConcurrentMap<String, PermissionAttachment> permissionAttachments =
            new ConcurrentHashMap<>();
    private final java.util.concurrent.ConcurrentLinkedQueue<ActionPacket> actionQueue =
            new java.util.concurrent.ConcurrentLinkedQueue<>();
    private long lastActionId;
    private long transitionId;
    private boolean transitionPending;
    private long transitionDeadlineTick;
    private long lastResyncTick = Long.MIN_VALUE;
    private org.powernukkitx.level.Location previousLocation;
    private org.powernukkitx.level.Level previousLevel;
    private org.cloudburstmc.math.vector.Vector3f lastSnapshot;
    private boolean restoringTransition;

    public BackendSession(Player player) {
        this.playerId = player.getUniqueId();
    }

    public UUID playerId() {
        return playerId;
    }

    public long transitionId() {
        return transitionId;
    }

    public boolean transitionPending() {
        return transitionPending;
    }

    public long transitionDeadlineTick() {
        return transitionDeadlineTick;
    }

    public boolean restoringTransition() {
        return restoringTransition;
    }

    public void restoringTransition(boolean value) {
        restoringTransition = value;
    }

    public void enqueueAction(ActionPacket action) {
        actionQueue.add(action);
    }

    public ActionPacket pollAction() {
        return actionQueue.poll();
    }

    public boolean hasActions() {
        return !actionQueue.isEmpty();
    }

    public boolean isStaleAction(ActionPacket action) {
        if (action.actionId <= lastActionId) return true;
        lastActionId = action.actionId;
        return transitionPending || action.transitionId != transitionId;
    }

    public long beginTransition(Player player, org.powernukkitx.level.Level origin) {
        if (!transitionPending) {
            previousLocation = player.getLocation().clone();
            previousLevel = origin;
        }
        transitionPending = true;
        transitionId++;
        transitionDeadlineTick = player.getServer().getTickLong() + 100;
        lastSnapshot = null;
        return transitionId;
    }

    public boolean completeTransition(long receivedTransitionId) {
        if (receivedTransitionId != transitionId) return false;
        transitionPending = false;
        previousLocation = null;
        previousLevel = null;
        return true;
    }

    public org.powernukkitx.level.Location previousLocation() {
        return previousLocation;
    }

    public org.powernukkitx.level.Level previousLevel() {
        return previousLevel;
    }

    public long beginRollback(long tick) {
        transitionPending = true;
        previousLocation = null;
        previousLevel = null;
        transitionId++;
        transitionDeadlineTick = tick + 100;
        lastSnapshot = null;
        return transitionId;
    }

    public void abortTransition(long expectedId) {
        if (transitionId == expectedId) completeTransition(expectedId);
    }

    public boolean allowResync(long currentTick) {
        if (lastResyncTick != Long.MIN_VALUE && currentTick - lastResyncTick < 10) return false;
        lastResyncTick = currentTick;
        return true;
    }

    public boolean shouldPublish(org.cloudburstmc.math.vector.Vector3f current) {
        if (transitionPending || current.equals(lastSnapshot)) return false;
        lastSnapshot = current;
        return true;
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
        actionQueue.clear();
        transitionPending = false;
        previousLocation = null;
        previousLevel = null;
    }

    private void removePermissionAttachment(Player player, String key) {
        PermissionAttachment old = permissionAttachments.remove(key);
        if (old != null) player.removeAttachment(old);
    }
}
