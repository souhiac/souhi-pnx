package dev.souhi.pnx.handler;

import dev.souhi.pnx.protocol.PlayerPositionAckPacket;
import dev.souhi.pnx.protocol.PlayerResyncPacket;
import dev.souhi.pnx.session.BackendSession;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.cloudburstmc.math.vector.Vector2i;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.powernukkitx.Player;
import org.powernukkitx.level.Level;
import org.powernukkitx.math.Vector3;

/** Runs bounded resynchronization through PNX's own player, block, and chunk APIs. */
public final class ResyncProcessor {
    public void process(Player player, BackendSession session, PlayerResyncPacket request) {
        if (!session.matchesWorld(request.transitionId, player.getLevel().getId())) return;
        int flags = request.flags;
        syncState(player, flags);
        if (!session.matchesWorld(request.transitionId, player.getLevel().getId())) return;
        if ((flags & PlayerResyncPacket.PLAYER_STATE) != 0) publishSnapshot(player, session, true);
        if ((flags & PlayerResyncPacket.BLOCKS) != 0) resyncBlocks(player, session, request);
        if ((flags & PlayerResyncPacket.CHUNKS) != 0) resyncChunks(player, session, request);
    }

    public void syncAll(Player player) {
        syncState(
                player,
                PlayerResyncPacket.INVENTORY
                        | PlayerResyncPacket.ATTRIBUTES
                        | PlayerResyncPacket.PLAYER_STATE);
    }

    private void syncState(Player player, int flags) {
        if ((flags & PlayerResyncPacket.INVENTORY) != 0) player.syncInventory();
        if ((flags & PlayerResyncPacket.ATTRIBUTES) != 0) player.syncAttributes();
        if ((flags & PlayerResyncPacket.PLAYER_STATE) != 0) {
            player.sendData(player);
            player.getAdventureSettings().sendAbilities(List.of(player));
            player.getAdventureSettings().updateAdventureSettings();
        }
    }

    static Vector3f position(Player player) {
        return Vector3f.from((float) player.getX(), (float) player.getY(), (float) player.getZ());
    }

    public void publishSnapshot(Player player, BackendSession session, boolean force) {
        if (!player.isOnline() || !session.inLevel(player.getLevel().getId())) return;
        Vector3f position = position(player);
        if (!session.shouldPublish(position, force)) return;
        PlayerPositionAckPacket packet = new PlayerPositionAckPacket();
        packet.transitionId = session.transitionId();
        packet.position = position;
        player.sendPacket(packet);
    }

    private static void resyncBlocks(
            Player player, BackendSession session, PlayerResyncPacket request) {
        Level level = player.getLevel();
        Set<Vector3i> nearby = new LinkedHashSet<>();
        int[][] offsets = {
            {0, 0, 0},
            {1, 0, 0},
            {-1, 0, 0},
            {0, 1, 0},
            {0, -1, 0},
            {0, 0, 1},
            {0, 0, -1}
        };
        for (Vector3i requested : request.blockPositions) {
            for (int[] offset : offsets) {
                nearby.add(
                        Vector3i.from(
                                requested.getX() + offset[0],
                                requested.getY() + offset[1],
                                requested.getZ() + offset[2]));
            }
        }

        for (Vector3i position : nearby) {
            if (!session.matchesWorld(request.transitionId, player.getLevel().getId())) return;
            if (!level.isYInRange(position.getY())) continue;
            if (distanceSquared(player, position.getX(), position.getY(), position.getZ())
                    > 64 * 64) continue;
            if (level.getChunkIfLoaded(position.getX() >> 4, position.getZ() >> 4) == null)
                continue;
            Vector3 blockPosition = new Vector3(position.getX(), position.getY(), position.getZ());
            level.sendBlocks(
                    new Player[] {player},
                    new Vector3[] {blockPosition},
                    UpdateBlockPacket.FLAG_ALL_PRIORITY);
        }
    }

    private static void resyncChunks(
            Player player, BackendSession session, PlayerResyncPacket request) {
        Level level = player.getLevel();
        int playerChunkX = ((int) Math.floor(player.getX())) >> 4;
        int playerChunkZ = ((int) Math.floor(player.getZ())) >> 4;
        for (Vector2i chunk : request.chunkPositions) {
            if (!session.matchesWorld(request.transitionId, player.getLevel().getId())) return;
            if (Math.abs((long) chunk.getX() - playerChunkX) > 4
                    || Math.abs((long) chunk.getY() - playerChunkZ) > 4) continue;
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
