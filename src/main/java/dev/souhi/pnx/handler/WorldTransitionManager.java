package dev.souhi.pnx.handler;

import dev.souhi.pnx.protocol.PlayerChangeWorldPacket;
import dev.souhi.pnx.protocol.PlayerWorldReadyPacket;
import dev.souhi.pnx.session.BackendSession;
import dev.souhi.pnx.session.SessionRegistry;
import org.cloudburstmc.math.vector.Vector3f;
import org.powernukkitx.Player;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.entity.EntityLevelChangeEvent;
import org.powernukkitx.event.player.PlayerTeleportEvent;
import org.powernukkitx.level.Level;
import org.powernukkitx.plugin.Plugin;

/** Coordinates PNX level changes with Souhi's acknowledgement barrier. */
public final class WorldTransitionManager implements Listener {
    private final Plugin plugin;
    private final SessionRegistry sessions;

    public WorldTransitionManager(Plugin plugin, SessionRegistry sessions) {
        this.plugin = plugin;
        this.sessions = sessions;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLevelChange(EntityLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        BackendSession session = sessions.getOrCreate(player);
        if (session.restoringTransition()) return;
        long transitionId = session.beginTransition(player, event.getOrigin());
        player.getServer()
                .getScheduler()
                .scheduleDelayedTask(
                        plugin,
                        () -> {
                            if (!player.isOnline() || session.transitionId() != transitionId)
                                return;
                            if (player.getLevel() != event.getTarget()) {
                                session.abortTransition(transitionId);
                                return;
                            }
                            sendWorldChange(player, session);
                        },
                        1);
        player.getServer()
                .getScheduler()
                .scheduleDelayedTask(
                        plugin, () -> rollbackAfterTimeout(player, session, transitionId), 100);
    }

    public void onWorldReady(Player player, BackendSession session, PlayerWorldReadyPacket packet) {
        if (packet.acknowledged || !session.completeTransition(packet.transitionId)) return;
        PlayerWorldReadyPacket confirmation = new PlayerWorldReadyPacket();
        confirmation.transitionId = packet.transitionId;
        confirmation.acknowledged = true;
        player.sendPacket(confirmation);
    }

    public void sendWorldChange(Player player, BackendSession session) {
        Level level = player.getLevel();
        PlayerChangeWorldPacket packet = new PlayerChangeWorldPacket();
        packet.transitionId = session.transitionId();
        packet.worldId = level.getFolderName();
        packet.dimension = level.getDimension();
        packet.position = position(player);
        packet.yaw = (float) player.getYaw();
        packet.pitch = (float) player.getPitch();
        player.sendPacket(packet);
    }

    private void rollbackAfterTimeout(Player player, BackendSession session, long expectedId) {
        if (!player.isOnline()
                || !session.transitionPending()
                || session.transitionId() != expectedId) return;
        Level previousLevel = session.previousLevel();
        org.powernukkitx.level.Location previousLocation = session.previousLocation();
        if (previousLevel == null || previousLocation == null) {
            session.abortTransition(expectedId);
            return;
        }

        session.restoringTransition(true);
        try {
            if (player.getLevel() != previousLevel && !player.switchLevel(previousLevel)) {
                session.abortTransition(expectedId);
                return;
            }
            player.teleport(previousLocation, PlayerTeleportEvent.TeleportCause.PLUGIN, true);
        } finally {
            session.restoringTransition(false);
        }

        long rollbackId = session.beginRollback(player.getServer().getTickLong());
        sendWorldChange(player, session);
        player.getServer()
                .getScheduler()
                .scheduleDelayedTask(plugin, () -> session.abortTransition(rollbackId), 100);
    }

    private static Vector3f position(Player player) {
        return Vector3f.from((float) player.getX(), (float) player.getY(), (float) player.getZ());
    }
}
