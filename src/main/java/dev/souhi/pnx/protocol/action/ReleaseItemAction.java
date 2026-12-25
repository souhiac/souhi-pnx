package dev.souhi.pnx.protocol.action;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.common.util.VarInts;

public record ReleaseItemAction(int hotbarSlot, Hand hand, int actionType, Vector3f headPosition)
        implements HandAction {
    public static final int ID = 5;

    @Override
    public int typeId() {
        return ID;
    }

    @Override
    public void encode(ByteBuf b, BedrockCodecHelper h) {
        VarInts.writeUnsignedInt(b, hotbarSlot);
        hand.write(b);
        VarInts.writeUnsignedInt(b, actionType);
        h.writeVector3f(b, headPosition);
    }

    public static ReleaseItemAction decode(ByteBuf b, BedrockCodecHelper h) {
        return new ReleaseItemAction(
                VarInts.readUnsignedInt(b),
                Hand.read(b),
                VarInts.readUnsignedInt(b),
                h.readVector3f(b));
    }
}
