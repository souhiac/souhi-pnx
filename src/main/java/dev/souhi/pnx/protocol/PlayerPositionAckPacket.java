package dev.souhi.pnx.protocol;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketSerializer;
import org.cloudburstmc.protocol.common.util.VarInts;

public final class PlayerPositionAckPacket extends SouhiPacket {
    public static final int ID = 0x1FD;

    public long transitionId;
    public Vector3f position = Vector3f.ZERO;

    @Override
    public PlayerPositionAckPacket clone() {
        PlayerPositionAckPacket p = new PlayerPositionAckPacket();
        p.transitionId = transitionId;
        p.position = position;
        return p;
    }

    static final class Serializer implements BedrockPacketSerializer<PlayerPositionAckPacket> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, PlayerPositionAckPacket p) {
            VarInts.writeUnsignedLong(b, p.transitionId);
            h.writeVector3f(b, p.position);
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, PlayerPositionAckPacket p) {
            p.transitionId = VarInts.readUnsignedLong(b);
            p.position = h.readVector3f(b);
        }
    }
}
