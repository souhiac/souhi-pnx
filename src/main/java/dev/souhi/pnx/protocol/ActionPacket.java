package dev.souhi.pnx.protocol;

import dev.souhi.pnx.protocol.action.Action;
import dev.souhi.pnx.protocol.action.AttackAction;
import dev.souhi.pnx.protocol.action.HotbarAction;
import dev.souhi.pnx.protocol.action.InteractBlockAction;
import dev.souhi.pnx.protocol.action.InteractEntityAction;
import dev.souhi.pnx.protocol.action.ReleaseItemAction;
import dev.souhi.pnx.protocol.action.UseItemAction;
import io.netty.buffer.ByteBuf;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketSerializer;
import org.cloudburstmc.protocol.common.util.VarInts;

public final class ActionPacket extends SouhiPacket {
    public static final int ID = 0x1FA;

    public long actionId;
    public long transitionId;
    public Action action;

    @Override
    public ActionPacket clone() {
        ActionPacket p = new ActionPacket();
        p.actionId = actionId;
        p.transitionId = transitionId;
        p.action = action;
        return p;
    }

    static final class Serializer implements BedrockPacketSerializer<ActionPacket> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, ActionPacket p) {
            validate(p);
            VarInts.writeUnsignedLong(b, p.actionId);
            VarInts.writeUnsignedLong(b, p.transitionId);
            VarInts.writeUnsignedInt(b, p.action.typeId());
            p.action.encode(b, h);
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, ActionPacket p) {
            p.actionId = VarInts.readUnsignedLong(b);
            p.transitionId = VarInts.readUnsignedLong(b);
            int type = VarInts.readUnsignedInt(b);
            p.action =
                    switch (type) {
                        case HotbarAction.ID -> HotbarAction.decode(b, h);
                        case AttackAction.ID -> AttackAction.decode(b, h);
                        case InteractEntityAction.ID -> InteractEntityAction.decode(b, h);
                        case UseItemAction.ID -> UseItemAction.decode(b, h);
                        case InteractBlockAction.ID -> InteractBlockAction.decode(b, h);
                        case ReleaseItemAction.ID -> ReleaseItemAction.decode(b, h);
                        default ->
                                throw new IllegalArgumentException(
                                        "Unknown Souhi action type " + type);
                    };
            validate(p);
        }

        private static void validate(ActionPacket p) {
            if (p.actionId <= 0 || p.transitionId < 0 || p.action == null)
                throw new IllegalArgumentException("Invalid Souhi action");
        }
    }
}
