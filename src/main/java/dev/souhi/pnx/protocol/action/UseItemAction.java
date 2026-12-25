package dev.souhi.pnx.protocol.action;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.common.util.VarInts;

public record UseItemAction(
        int hotbarSlot, Hand hand, Vector3f playerPosition, Vector3f clickPosition)
        implements HandAction {
    public static final int ID = 3;

    @Override
    public int typeId() {
        return ID;
    }

    @Override
    public void encode(ByteBuf b, BedrockCodecHelper h) {
        VarInts.writeUnsignedInt(b, hotbarSlot);
        hand.write(b);
        h.writeVector3f(b, playerPosition);
        h.writeVector3f(b, clickPosition);
    }

    public static UseItemAction decode(ByteBuf b, BedrockCodecHelper h) {
        return new UseItemAction(
                VarInts.readUnsignedInt(b), Hand.read(b), h.readVector3f(b), h.readVector3f(b));
    }
}
