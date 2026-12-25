package dev.souhi.pnx.protocol.action;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUsePredictedResult;
import org.cloudburstmc.protocol.common.util.VarInts;

public record InteractBlockAction(
        int hotbarSlot,
        Hand hand,
        Vector3i blockPosition,
        int blockFace,
        Vector3f clickPosition,
        Vector3f playerPosition,
        int predictedResult)
        implements HandAction {
    public static final int ID = 4;

    @Override
    public int typeId() {
        return ID;
    }

    @Override
    public void encode(ByteBuf b, BedrockCodecHelper h) {
        VarInts.writeUnsignedInt(b, hotbarSlot);
        hand.write(b);
        VarInts.writeInt(b, blockPosition.getX());
        VarInts.writeInt(b, blockPosition.getY());
        VarInts.writeInt(b, blockPosition.getZ());
        VarInts.writeInt(b, blockFace);
        h.writeVector3f(b, clickPosition);
        h.writeVector3f(b, playerPosition);
        b.writeByte(predictedResult);
    }

    public static InteractBlockAction decode(ByteBuf b, BedrockCodecHelper h) {
        return new InteractBlockAction(
                VarInts.readUnsignedInt(b),
                Hand.read(b),
                Vector3i.from(VarInts.readInt(b), VarInts.readInt(b), VarInts.readInt(b)),
                VarInts.readInt(b),
                h.readVector3f(b),
                h.readVector3f(b),
                readPredictedResult(b));
    }

    private static int readPredictedResult(ByteBuf b) {
        int id = b.readUnsignedByte();
        var values = ItemUsePredictedResult.values();
        if (id >= values.length) throw new IllegalArgumentException("Invalid predicted result");
        return id;
    }
}
