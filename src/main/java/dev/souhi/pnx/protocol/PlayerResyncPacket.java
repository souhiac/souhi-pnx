package dev.souhi.pnx.protocol;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import org.cloudburstmc.math.vector.Vector2i;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketSerializer;
import org.cloudburstmc.protocol.common.util.VarInts;

public final class PlayerResyncPacket extends SouhiPacket {
    public static final int ID = 0x1FE;

    public static final int INVENTORY = 1,
            ATTRIBUTES = 2,
            PLAYER_STATE = 4,
            BLOCKS = 8,
            CHUNKS = 16;
    public static final int MAX_BLOCKS = 16, MAX_CHUNKS = 4;
    private static final int ALL = INVENTORY | ATTRIBUTES | PLAYER_STATE | BLOCKS | CHUNKS;
    public int flags;
    public long transitionId;
    public final List<Vector3i> blockPositions = new ArrayList<>();
    public final List<Vector2i> chunkPositions = new ArrayList<>();

    public boolean hasValidPayload() {
        return transitionId >= 0
                && flags != 0
                && (flags & ~ALL) == 0
                && blockPositions.size() <= MAX_BLOCKS
                && chunkPositions.size() <= MAX_CHUNKS
                && ((flags & BLOCKS) != 0) == !blockPositions.isEmpty()
                && ((flags & CHUNKS) != 0) == !chunkPositions.isEmpty();
    }

    @Override
    public PlayerResyncPacket clone() {
        PlayerResyncPacket p = new PlayerResyncPacket();
        p.flags = flags;
        p.transitionId = transitionId;
        p.blockPositions.addAll(blockPositions);
        p.chunkPositions.addAll(chunkPositions);
        return p;
    }

    static final class Serializer implements BedrockPacketSerializer<PlayerResyncPacket> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, PlayerResyncPacket p) {
            validate(p);
            b.writeByte(p.flags);
            VarInts.writeUnsignedLong(b, p.transitionId);
            VarInts.writeUnsignedInt(b, p.blockPositions.size());
            for (Vector3i pos : p.blockPositions) {
                VarInts.writeInt(b, pos.getX());
                VarInts.writeInt(b, pos.getY());
                VarInts.writeInt(b, pos.getZ());
            }
            VarInts.writeUnsignedInt(b, p.chunkPositions.size());
            for (Vector2i pos : p.chunkPositions) {
                VarInts.writeInt(b, pos.getX());
                VarInts.writeInt(b, pos.getY());
            }
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, PlayerResyncPacket p) {
            p.flags = b.readUnsignedByte();
            p.transitionId = VarInts.readUnsignedLong(b);
            p.blockPositions.clear();
            int blocks = readCount(b, PlayerResyncPacket.MAX_BLOCKS);
            for (int i = 0; i < blocks; i++)
                p.blockPositions.add(
                        Vector3i.from(VarInts.readInt(b), VarInts.readInt(b), VarInts.readInt(b)));
            p.chunkPositions.clear();
            int chunks = readCount(b, PlayerResyncPacket.MAX_CHUNKS);
            for (int i = 0; i < chunks; i++)
                p.chunkPositions.add(Vector2i.from(VarInts.readInt(b), VarInts.readInt(b)));
            validate(p);
        }

        private static int readCount(ByteBuf b, int max) {
            int count = VarInts.readUnsignedInt(b);
            if (count < 0 || count > max)
                throw new IllegalArgumentException("Too many positions in player resync");
            return count;
        }

        private static void validate(PlayerResyncPacket p) {
            if (!p.hasValidPayload())
                throw new IllegalArgumentException("Invalid player resync payload");
        }
    }
}
