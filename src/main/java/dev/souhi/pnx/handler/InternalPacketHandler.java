package dev.souhi.pnx.handler;

import dev.souhi.pnx.protocol.ActionPacket;
import dev.souhi.pnx.protocol.PermissionPacket;
import dev.souhi.pnx.protocol.PlayerResyncPacket;
import dev.souhi.pnx.protocol.PlayerWorldReadyPacket;
import dev.souhi.pnx.protocol.TeleportPacket;
import dev.souhi.pnx.session.BackendSession;
import dev.souhi.pnx.session.SessionRegistry;
import org.powernukkitx.Player;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.player.PlayerQuitEvent;
import org.powernukkitx.event.server.PacketReceiveEvent;
import org.powernukkitx.level.Location;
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
        BackendSession session = sessions.getOrCreate(player);
        Object packet = event.getPacket();
        if (packet instanceof ActionPacket action) {
            actions.enqueue(player, action);
        } else if (packet instanceof PermissionPacket permission) {
            schedule(player, () -> session.updatePermissions(player, permission, plugin));
        } else if (packet instanceof TeleportPacket teleport) {
            schedule(player, () -> applyTeleport(player, teleport));
        } else if (packet instanceof PlayerWorldReadyPacket ready) {
            schedule(player, () -> transitions.onWorldReady(player, session, ready));
        } else if (packet instanceof PlayerResyncPacket request) {
            schedule(
                    player,
                    () -> {
                        int syncedFlags = resync.process(player, session, request);
                        if ((syncedFlags & PlayerResyncPacket.PLAYER_STATE) != 0)
                            resync.publishSnapshot(player, session);
                    });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer());
    }

    private void applyTeleport(Player player, TeleportPacket packet) {
        if (!finite(
                packet.position.getX(),
                packet.position.getY(),
                packet.position.getZ(),
                packet.yaw,
                packet.pitch)) return;
        Location destination =
                new Location(
                        packet.position.getX(),
                        packet.position.getY(),
                        packet.position.getZ(),
                        packet.yaw,
                        packet.pitch,
                        player.getLevel());
        if (player.teleport(
                destination,
                org.powernukkitx.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN,
                true)) {
            resync.publishSnapshot(player, sessions.getOrCreate(player));
        }
    }

    private void schedule(Player player, Runnable task) {
        player.getServer().getScheduler().scheduleTask(plugin, task);
    }

    private static boolean finite(float... values) {
        for (float value : values) if (!Float.isFinite(value)) return false;
        return true;
    }
}
