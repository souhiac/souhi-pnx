package dev.souhi.pnx.handler;

import dev.souhi.pnx.protocol.PlayerChangeWorldPacket;
import dev.souhi.pnx.protocol.PlayerWorldReadyPacket;
import dev.souhi.pnx.session.BackendSession;
import org.powernukkitx.Player;
import org.powernukkitx.level.Level;

/**
 * Only publish levels that the player actually entered. PNX sends the first chunks from within the
 * teleport, so the level is announced before them: the proxy drops everything it received earlier.
 */
public final class WorldTransitionManager {
    private final ResyncProcessor resync;

    public WorldTransitionManager(ResyncProcessor resync) {
        this.resync = resync;
    }

    /** Returns whether the player entered another level, announced in order with native packets. */
    public boolean announceIfChanged(Player player, BackendSession session) {
        Level level = player.getLevel();
        if (session.inLevel(level.getId())) return false;
        PlayerChangeWorldPacket packet = new PlayerChangeWorldPacket();
        packet.transitionId = session.transitionId() + 1;
        packet.worldId = level.getFolderName();
        packet.dimension = level.getDimension();
        packet.position = ResyncProcessor.position(player);
        packet.yaw = (float) player.getYaw();
        packet.pitch = (float) player.getPitch();
        session.announced(level.getId(), System.nanoTime());
        player.sendPacket(packet);
        return true;
    }

    public void tick(Player player, BackendSession session) {
        if (announceIfChanged(player, session)) return;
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
        // A send listener may have started another transition during confirmation.
        if (pending && session.completeTransition(packet.transitionId, player.getLevel().getId())) {
            resync.publishSnapshot(player, session, true);
        }
    }
}
