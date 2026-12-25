package dev.souhi.pnx.protocol.action;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.common.util.VarInts;

public record AttackAction(long runtimeEntityId, int hotbarSlot, Hand hand) implements HandAction {
    public static final int ID = 1;

    @Override
    public int typeId() {
        return ID;
    }

    @Override
    public void encode(ByteBuf b, BedrockCodecHelper h) {
        VarInts.writeUnsignedLong(b, runtimeEntityId);
        b.writeByte(hotbarSlot);
        hand.write(b);
    }

    public static AttackAction decode(ByteBuf b, BedrockCodecHelper h) {
        return new AttackAction(VarInts.readUnsignedLong(b), b.readByte(), Hand.read(b));
    }
}
