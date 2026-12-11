package dev.souhi.pnx.protocol;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketSerializer;
import org.cloudburstmc.protocol.common.util.VarInts;

public final class PlayerChangeWorldPacket extends SouhiPacket {
    public static final int ID = 0x1FB;

    public long transitionId;
    public String worldId = "";
    public int dimension;
    public Vector3f position = Vector3f.ZERO;
    public float yaw;
    public float pitch;

    @Override
    public PlayerChangeWorldPacket clone() {
        PlayerChangeWorldPacket p = new PlayerChangeWorldPacket();
        p.transitionId = transitionId;
        p.worldId = worldId;
        p.dimension = dimension;
        p.position = position;
        p.yaw = yaw;
        p.pitch = pitch;
        return p;
    }

    static final class Serializer implements BedrockPacketSerializer<PlayerChangeWorldPacket> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, PlayerChangeWorldPacket p) {
            VarInts.writeUnsignedLong(b, p.transitionId);
            h.writeString(b, p.worldId);
            VarInts.writeInt(b, p.dimension);
            h.writeVector3f(b, p.position);
            b.writeFloatLE(p.yaw);
            b.writeFloatLE(p.pitch);
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, PlayerChangeWorldPacket p) {
            p.transitionId = VarInts.readUnsignedLong(b);
            p.worldId = h.readString(b);
            p.dimension = VarInts.readInt(b);
            p.position = h.readVector3f(b);
            p.yaw = b.readFloatLE();
            p.pitch = b.readFloatLE();
        }
    }
}
