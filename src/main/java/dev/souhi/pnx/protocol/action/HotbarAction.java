package dev.souhi.pnx.protocol.action;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;

public record HotbarAction(int slot) implements Action {
    public static final int ID = 0;

    @Override
    public int typeId() {
        return ID;
    }

    @Override
    public void encode(ByteBuf b, BedrockCodecHelper h) {
        b.writeByte(slot);
    }

    public static HotbarAction decode(ByteBuf b, BedrockCodecHelper h) {
        return new HotbarAction(b.readUnsignedByte());
    }
}
