package dev.souhi.pnx.handler;

import dev.souhi.pnx.protocol.PlayerChangeWorldPacket;
import dev.souhi.pnx.protocol.PlayerWorldReadyPacket;
import dev.souhi.pnx.session.BackendSession;
import org.powernukkitx.Player;
import org.powernukkitx.level.Level;

/** Only publish levels that the player actually entered, after PNX has resolved the change. */
public final class WorldTransitionManager {
    private final ResyncProcessor resync;

    public WorldTransitionManager(ResyncProcessor resync) {
        this.resync = resync;
    }

    public void tick(Player player, BackendSession session) {
        Level level = player.getLevel();
        if (!session.inLevel(level.getId())) {
            PlayerChangeWorldPacket packet = new PlayerChangeWorldPacket();
            packet.transitionId = session.transitionId() + 1;
            packet.worldId = level.getFolderName();
            packet.dimension = level.getDimension();
            packet.position = ResyncProcessor.position(player);
            packet.yaw = (float) player.getYaw();
            packet.pitch = (float) player.getPitch();
            if (player.sendPacketImmediately(packet)) {
                session.announced(level.getId(), System.nanoTime());
            } else {
                player.close("Souhi world announcement failed.");
            }
            return;
        }
        if (session.expired(System.nanoTime())) {
            player.close("Souhi world sync timed out.");
            return;
        }
        resync.publishSnapshot(player, session, false);
    }

    public void onWorldReady(Player player, BackendSession session, PlayerWorldReadyPacket packet) {
        if (packet.acknowledged
                || packet.transitionId <= 0
                || !session.matchesWorld(packet.transitionId, player.getLevel().getId())) return;
        boolean pending = session.transitionPending();
        if (pending) resync.syncAll(player);
        if (!session.matchesWorld(packet.transitionId, player.getLevel().getId())) return;
        PlayerWorldReadyPacket confirmation = new PlayerWorldReadyPacket();
        confirmation.transitionId = packet.transitionId;
        confirmation.acknowledged = true;
        player.sendPacket(confirmation);
        if (pending) {
            session.completeTransition();
            resync.publishSnapshot(player, session, true);
        }
    }
}
