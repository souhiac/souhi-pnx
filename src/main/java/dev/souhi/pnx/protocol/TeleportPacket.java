package dev.souhi.pnx.protocol;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketSerializer;

public final class TeleportPacket extends SouhiPacket {
    public static final int ID = 0x1F9;

    public Vector3f position = Vector3f.ZERO;
    public float yaw;
    public float pitch;
    public boolean onGround;

    @Override
    public TeleportPacket clone() {
        TeleportPacket p = new TeleportPacket();
        p.position = position;
        p.yaw = yaw;
        p.pitch = pitch;
        p.onGround = onGround;
        return p;
    }

    static final class Serializer implements BedrockPacketSerializer<TeleportPacket> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, TeleportPacket p) {
            h.writeVector3f(b, p.position);
            b.writeFloatLE(p.yaw);
            b.writeFloatLE(p.pitch);
            b.writeBoolean(p.onGround);
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, TeleportPacket p) {
            p.position = h.readVector3f(b);
            p.yaw = b.readFloatLE();
            p.pitch = b.readFloatLE();
            p.onGround = b.readBoolean();
        }
    }
}
