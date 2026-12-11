package dev.souhi.pnx.handler;

import dev.souhi.pnx.protocol.PlayerPositionAckPacket;
import dev.souhi.pnx.protocol.PlayerResyncPacket;
import dev.souhi.pnx.session.BackendSession;
import org.cloudburstmc.math.vector.Vector2i;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.powernukkitx.Player;
import org.powernukkitx.level.Level;
import org.powernukkitx.math.Vector3;

/** Runs bounded resynchronization through PNX's own player, block, and chunk APIs. */
public final class ResyncProcessor {
    public int process(Player player, BackendSession session, PlayerResyncPacket request) {
        long tick = player.getServer().getTickLong();
        if (session.transitionPending() || request.transitionId != session.transitionId()) return 0;

        int flags = request.flags;
        int throttledFlags = flags & ~PlayerResyncPacket.BLOCKS;
        if (throttledFlags != 0 && !session.allowResync(tick)) {
            flags &= PlayerResyncPacket.BLOCKS;
        }
        if (flags == 0) return 0;

        if ((flags & PlayerResyncPacket.INVENTORY) != 0) player.syncInventory();
        if ((flags & PlayerResyncPacket.ATTRIBUTES) != 0) player.syncAttributes();
        if ((flags & PlayerResyncPacket.PLAYER_STATE) != 0) player.sendData(player);
        if ((flags & PlayerResyncPacket.BLOCKS) != 0)
            resyncBlocks(player, request.blockPositions);
        if ((flags & PlayerResyncPacket.CHUNKS) != 0)
            resyncChunks(player, request.chunkPositions);
        return flags;
    }

    public void publishSnapshot(Player player, BackendSession session) {
        if (session.transitionPending() || !player.isOnline()) return;
        Vector3f position =
                Vector3f.from((float) player.getX(), (float) player.getY(), (float) player.getZ());
        if (!session.shouldPublish(position)) return;
        PlayerPositionAckPacket packet = new PlayerPositionAckPacket();
        packet.transitionId = session.transitionId();
        packet.position = position;
        player.sendPacket(packet);
    }

    private static void resyncBlocks(Player player, java.util.List<Vector3i> positions) {
        Level level = player.getLevel();
        for (Vector3i position : positions) {
            if (distanceSquared(player, position.getX(), position.getY(), position.getZ())
                    > 64 * 64) continue;
            if (level.getChunkIfLoaded(position.getX() >> 4, position.getZ() >> 4) == null)
                continue;
            Vector3 blockPosition = new Vector3(position.getX(), position.getY(), position.getZ());
            level.sendBlocks(
                    new Player[] {player},
                    new Vector3[] {blockPosition},
                    UpdateBlockPacket.FLAG_ALL_PRIORITY,
                    0);
        }
    }

    private static void resyncChunks(Player player, java.util.List<Vector2i> positions) {
        Level level = player.getLevel();
        int playerChunkX = ((int) Math.floor(player.getX())) >> 4;
        int playerChunkZ = ((int) Math.floor(player.getZ())) >> 4;
        for (Vector2i chunk : positions) {
            if (Math.abs(chunk.getX() - playerChunkX) > 4
                    || Math.abs(chunk.getY() - playerChunkZ) > 4) continue;
            if (level.getChunkIfLoaded(chunk.getX(), chunk.getY()) == null) continue;
            long hash = Level.chunkHash(chunk.getX(), chunk.getY());
            if (!player.getPlayerChunkManager().isSentChunk(hash)) continue;
            level.requestChunk(chunk.getX(), chunk.getY(), player);
        }
    }

    private static double distanceSquared(Player player, int x, int y, int z) {
        double dx = player.getX() - x;
        double dy = player.getY() - y;
        double dz = player.getZ() - z;
        return dx * dx + dy * dy + dz * dz;
    }
}
