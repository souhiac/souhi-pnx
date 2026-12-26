package dev.souhi.pnx.handler;

import dev.souhi.pnx.protocol.ActionPacket;
import dev.souhi.pnx.protocol.PermissionPacket;
import dev.souhi.pnx.protocol.PlayerResyncPacket;
import dev.souhi.pnx.protocol.PlayerWorldReadyPacket;
import dev.souhi.pnx.protocol.TeleportPacket;
import dev.souhi.pnx.session.BackendSession;
import dev.souhi.pnx.session.SessionRegistry;
import org.cloudburstmc.protocol.bedrock.packet.NetworkChunkPublisherUpdatePacket;
import org.powernukkitx.Player;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.player.PlayerJoinEvent;
import org.powernukkitx.event.player.PlayerQuitEvent;
import org.powernukkitx.event.server.PacketReceiveEvent;
import org.powernukkitx.event.server.PacketSendEvent;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.plugin.Plugin;

/** Single entry point for Souhi packets decoded by PNX's native network pipeline. */
public final class InternalPacketHandler implements Listener {
    private final Plugin plugin;
    private final SessionRegistry sessions;
    private final ActionProcessor actions;
    private final ResyncProcessor resync;
    private final WorldTransitionManager transitions;

    public InternalPacketHandler(
            Plugin plugin,
            SessionRegistry sessions,
            ActionProcessor actions,
            ResyncProcessor resync,
            WorldTransitionManager transitions) {
        this.plugin = plugin;
        this.sessions = sessions;
        this.actions = actions;
        this.resync = resync;
        this.transitions = transitions;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPacketReceive(PacketReceiveEvent event) {
        if (!(event.getPacket() instanceof dev.souhi.pnx.protocol.SouhiPacket)) return;
        event.setCancelled();
        Player player = event.getPlayer();
        if (player == null) return;
        BackendSession session = sessions.get(player);
        if (session == null) return;
        Object packet = event.getPacket();
        long receivedWorld = session.transitionId();
        plugin.getServer()
                .getScheduler()
                .scheduleTask(
                        plugin,
                        () -> {
                            if (!player.isOnline() || sessions.get(player) != session) return;
                            if (packet instanceof ActionPacket action) {
                                actions.process(player, session, action);
                            } else if (packet instanceof PermissionPacket permission) {
                                session.updatePermissions(player, permission, plugin);
                            } else if (packet instanceof TeleportPacket teleport) {
                                if (!session.transitionPending()
                                        && session.matchesWorld(
                                                receivedWorld, player.getLevel().getId()))
                                    applyTeleport(player, session, teleport);
                            } else if (packet instanceof PlayerWorldReadyPacket ready) {
                                transitions.onWorldReady(player, session, ready);
                            } else if (packet instanceof PlayerResyncPacket request) {
                                resync.process(player, session, request);
                            }
                        });
    }

    /** PNX publishes the chunk view right before the first chunks of a level. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPacketSend(PacketSendEvent event) {
        if (!(event.getPacket() instanceof NetworkChunkPublisherUpdatePacket)) return;
        Player player = event.getPlayer();
        BackendSession session = sessions.get(player);
        if (session != null) transitions.announceIfChanged(player, session);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        sessions.getOrCreate(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer());
    }

    private void applyTeleport(Player player, BackendSession session, TeleportPacket packet) {
        if (!finite(
                packet.position.getX(),
                packet.position.getY(),
                packet.position.getZ(),
                packet.yaw,
                packet.pitch)) return;
        Vector3 destination = Vector3.fromNetwork(packet.position);
        if (player.setPositionAndRotation(destination, packet.yaw, packet.pitch)) {
            player.onGround = packet.onGround;
        }
        resync.publishSnapshot(player, session, true);
    }

    private static boolean finite(float... values) {
        for (float value : values) if (!Float.isFinite(value)) return false;
        return true;
    }
}
