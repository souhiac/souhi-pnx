package dev.souhi.pnx.protocol;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketSerializer;
import org.cloudburstmc.protocol.common.util.VarInts;

public final class PlayerWorldReadyPacket extends SouhiPacket {
    public static final int ID = 0x1FC;

    public long transitionId;
    public boolean acknowledged;

    @Override
    public PlayerWorldReadyPacket clone() {
        PlayerWorldReadyPacket p = new PlayerWorldReadyPacket();
        p.transitionId = transitionId;
        p.acknowledged = acknowledged;
        return p;
    }

    static final class Serializer implements BedrockPacketSerializer<PlayerWorldReadyPacket> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, PlayerWorldReadyPacket p) {
            VarInts.writeUnsignedLong(b, p.transitionId);
            b.writeBoolean(p.acknowledged);
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, PlayerWorldReadyPacket p) {
            p.transitionId = VarInts.readUnsignedLong(b);
            p.acknowledged = b.readBoolean();
        }
    }
}
