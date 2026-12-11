package dev.souhi.pnx.protocol;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketSerializer;
import org.cloudburstmc.protocol.common.util.VarInts;

public final class PlayerActionResultsPacket extends SouhiPacket {
    public static final int ID = 0x1FF;

    public static final int MAX_RESULTS = 128;
    public final List<ActionResult> results = new ArrayList<>();

    @Override
    public PlayerActionResultsPacket clone() {
        PlayerActionResultsPacket p = new PlayerActionResultsPacket();
        p.results.addAll(results);
        return p;
    }

    public record ActionResult(long actionId, long transitionId, ResultStatus status) {}

    public enum ResultStatus {
        APPLIED(0),
        REJECTED(1),
        STALE(2),
        PROCESSED(3);
        public final int id;

        ResultStatus(int id) {
            this.id = id;
        }

        public static ResultStatus fromId(int id) {
            for (ResultStatus value : values()) if (value.id == id) return value;
            throw new IllegalArgumentException("Unknown action result " + id);
        }
    }

    static final class Serializer implements BedrockPacketSerializer<PlayerActionResultsPacket> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, PlayerActionResultsPacket p) {
            validate(p.results);
            VarInts.writeUnsignedInt(b, p.results.size());
            for (ActionResult r : p.results) {
                VarInts.writeUnsignedLong(b, r.actionId());
                VarInts.writeUnsignedLong(b, r.transitionId());
                b.writeByte(r.status().id);
            }
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, PlayerActionResultsPacket p) {
            int count = VarInts.readUnsignedInt(b);
            if (count < 1 || count > PlayerActionResultsPacket.MAX_RESULTS)
                throw new IllegalArgumentException("Invalid action results count");
            List<ActionResult> results = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                ActionResult r =
                        new ActionResult(
                                VarInts.readUnsignedLong(b),
                                VarInts.readUnsignedLong(b),
                                ResultStatus.fromId(b.readUnsignedByte()));
                validate(r);
                results.add(r);
            }
            p.results.clear();
            p.results.addAll(results);
        }

        private static void validate(List<ActionResult> results) {
            if (results.size() < 1 || results.size() > PlayerActionResultsPacket.MAX_RESULTS)
                throw new IllegalArgumentException("Invalid action results count");
            results.forEach(Serializer::validate);
        }

        private static void validate(ActionResult r) {
            if (r == null || r.actionId() <= 0 || r.transitionId() < 0 || r.status() == null)
                throw new IllegalArgumentException("Invalid action result entry");
        }
    }
}
