package dev.souhi.pnx.protocol.action;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.common.util.VarInts;

public record InteractEntityAction(
        long runtimeEntityId, int hotbarSlot, Hand hand, Vector3f clickPosition)
        implements HandAction {
    public static final int ID = 2;

    @Override
    public int typeId() {
        return ID;
    }

    @Override
    public void encode(ByteBuf b, BedrockCodecHelper h) {
        VarInts.writeUnsignedLong(b, runtimeEntityId);
        b.writeByte(hotbarSlot);
        hand.write(b);
        h.writeVector3f(b, clickPosition);
    }

    public static InteractEntityAction decode(ByteBuf b, BedrockCodecHelper h) {
        return new InteractEntityAction(
                VarInts.readUnsignedLong(b), b.readByte(), Hand.read(b), h.readVector3f(b));
    }
}
