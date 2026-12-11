package dev.souhi.pnx.protocol;

import static dev.souhi.pnx.protocol.Packets.*;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.cloudburstmc.math.vector.Vector2i;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketSerializer;
import org.cloudburstmc.protocol.bedrock.data.payload.inventory.transaction.ItemUsePredictedResult;
import org.cloudburstmc.protocol.common.util.VarInts;

/** Binary codecs matching the shared Souhi proxy and SouhiPM wire format. */
public final class PacketSerializers {
    private PacketSerializers() {}

    public static final class PermissionCodec implements BedrockPacketSerializer<Permission> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, Permission p) {
            h.writeString(b, p.uuid);
            b.writeByte(p.type.id);
            h.writeArray(b, p.permissions, (buf, helper, value) -> helper.writeString(buf, value));
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, Permission p) {
            p.uuid = h.readString(b);
            p.type = PermissionType.fromId(b.readUnsignedByte());
            p.permissions.clear();
            h.readArray(b, p.permissions, (buf, helper) -> helper.readString(buf), 2048);
        }
    }

    public static final class TeleportCodec implements BedrockPacketSerializer<Teleport> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, Teleport p) {
            h.writeVector3f(b, p.position);
            b.writeFloatLE(p.yaw);
            b.writeFloatLE(p.pitch);
            b.writeBoolean(p.onGround);
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, Teleport p) {
            p.position = h.readVector3f(b);
            p.yaw = b.readFloatLE();
            p.pitch = b.readFloatLE();
            p.onGround = b.readBoolean();
        }
    }

    public static final class ActionCodec implements BedrockPacketSerializer<Action> {
        private static final int HOTBAR = 0,
                ATTACK = 1,
                INTERACT_ENTITY = 2,
                USE_ITEM = 3,
                INTERACT_BLOCK = 4,
                RELEASE_ITEM = 5;

        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, Action p) {
            validate(p);
            VarInts.writeUnsignedLong(b, p.actionId);
            VarInts.writeUnsignedLong(b, p.transitionId);
            switch (p.action) {
                case Hotbar a -> {
                    VarInts.writeUnsignedInt(b, HOTBAR);
                    b.writeByte(a.slot());
                }
                case Attack a -> {
                    VarInts.writeUnsignedInt(b, ATTACK);
                    VarInts.writeUnsignedLong(b, a.runtimeEntityId());
                    b.writeByte(a.hotbarSlot());
                    writeHand(b, a.hand());
                }
                case InteractEntity a -> {
                    VarInts.writeUnsignedInt(b, INTERACT_ENTITY);
                    VarInts.writeUnsignedLong(b, a.runtimeEntityId());
                    b.writeByte(a.hotbarSlot());
                    writeHand(b, a.hand());
                    h.writeVector3f(b, a.clickPosition());
                }
                case UseItem a -> {
                    VarInts.writeUnsignedInt(b, USE_ITEM);
                    VarInts.writeUnsignedInt(b, a.hotbarSlot());
                    writeHand(b, a.hand());
                    h.writeVector3f(b, a.playerPosition());
                    h.writeVector3f(b, a.clickPosition());
                }
                case InteractBlock a -> {
                    VarInts.writeUnsignedInt(b, INTERACT_BLOCK);
                    VarInts.writeUnsignedInt(b, a.hotbarSlot());
                    writeHand(b, a.hand());
                    VarInts.writeInt(b, a.blockPosition().getX());
                    VarInts.writeInt(b, a.blockPosition().getY());
                    VarInts.writeInt(b, a.blockPosition().getZ());
                    VarInts.writeInt(b, a.blockFace());
                    h.writeVector3f(b, a.clickPosition());
                    h.writeVector3f(b, a.playerPosition());
                    b.writeByte(a.predictedResult());
                }
                case ReleaseItem a -> {
                    VarInts.writeUnsignedInt(b, RELEASE_ITEM);
                    VarInts.writeUnsignedInt(b, a.hotbarSlot());
                    writeHand(b, a.hand());
                    VarInts.writeUnsignedInt(b, a.actionType());
                    h.writeVector3f(b, a.headPosition());
                }
                case null -> throw new IllegalArgumentException("Missing action payload");
            }
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, Action p) {
            p.actionId = VarInts.readUnsignedLong(b);
            p.transitionId = VarInts.readUnsignedLong(b);
            int type = VarInts.readUnsignedInt(b);
            p.action =
                    switch (type) {
                        case HOTBAR -> new Hotbar(b.readUnsignedByte());
                        case ATTACK ->
                                new Attack(VarInts.readUnsignedLong(b), b.readByte(), readHand(b));
                        case INTERACT_ENTITY ->
                                new InteractEntity(
                                        VarInts.readUnsignedLong(b),
                                        b.readByte(),
                                        readHand(b),
                                        h.readVector3f(b));
                        case USE_ITEM ->
                                new UseItem(
                                        VarInts.readUnsignedInt(b),
                                        readHand(b),
                                        h.readVector3f(b),
                                        h.readVector3f(b));
                        case INTERACT_BLOCK ->
                                new InteractBlock(
                                        VarInts.readUnsignedInt(b),
                                        readHand(b),
                                        Vector3i.from(
                                                VarInts.readInt(b),
                                                VarInts.readInt(b),
                                                VarInts.readInt(b)),
                                        VarInts.readInt(b),
                                        h.readVector3f(b),
                                        h.readVector3f(b),
                                        readPredictedResult(b));
                        case RELEASE_ITEM ->
                                new ReleaseItem(
                                        VarInts.readUnsignedInt(b),
                                        readHand(b),
                                        VarInts.readUnsignedInt(b),
                                        h.readVector3f(b));
                        default ->
                                throw new IllegalArgumentException(
                                        "Unknown Souhi action type " + type);
                    };
            validate(p);
        }

        private static void validate(Action p) {
            if (p.actionId <= 0 || p.transitionId < 0 || p.action == null)
                throw new IllegalArgumentException("Invalid Souhi action");
        }

        private static void writeHand(ByteBuf b, Hand hand) {
            b.writeByte(
                    switch (Objects.requireNonNull(hand)) {
                        case MAIN_HAND -> 0;
                        case OFF_HAND -> 1;
                    });
        }

        private static Hand readHand(ByteBuf b) {
            return switch (b.readUnsignedByte()) {
                case 0 -> Hand.MAIN_HAND;
                case 1 -> Hand.OFF_HAND;
                default -> throw new IllegalArgumentException("Unknown Souhi action hand");
            };
        }

        private static int readPredictedResult(ByteBuf b) {
            int id = b.readUnsignedByte();
            var values = ItemUsePredictedResult.values();
            if (id >= values.length) throw new IllegalArgumentException("Invalid predicted result");
            return id;
        }
    }

    public static final class ChangeWorldCodec implements BedrockPacketSerializer<ChangeWorld> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, ChangeWorld p) {
            VarInts.writeUnsignedLong(b, p.transitionId);
            h.writeString(b, p.worldId);
            VarInts.writeInt(b, p.dimension);
            h.writeVector3f(b, p.position);
            b.writeFloatLE(p.yaw);
            b.writeFloatLE(p.pitch);
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, ChangeWorld p) {
            p.transitionId = VarInts.readUnsignedLong(b);
            p.worldId = h.readString(b);
            p.dimension = VarInts.readInt(b);
            p.position = h.readVector3f(b);
            p.yaw = b.readFloatLE();
            p.pitch = b.readFloatLE();
        }
    }

    public static final class WorldReadyCodec implements BedrockPacketSerializer<WorldReady> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, WorldReady p) {
            VarInts.writeUnsignedLong(b, p.transitionId);
            b.writeBoolean(p.acknowledged);
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, WorldReady p) {
            p.transitionId = VarInts.readUnsignedLong(b);
            p.acknowledged = b.readBoolean();
        }
    }

    public static final class PositionAckCodec implements BedrockPacketSerializer<PositionAck> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, PositionAck p) {
            VarInts.writeUnsignedLong(b, p.transitionId);
            h.writeVector3f(b, p.position);
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, PositionAck p) {
            p.transitionId = VarInts.readUnsignedLong(b);
            p.position = h.readVector3f(b);
        }
    }

    public static final class ResyncCodec implements BedrockPacketSerializer<Resync> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, Resync p) {
            validate(p);
            b.writeByte(p.flags);
            VarInts.writeUnsignedLong(b, p.transitionId);
            VarInts.writeUnsignedInt(b, p.blockPositions.size());
            for (Vector3i pos : p.blockPositions) {
                VarInts.writeInt(b, pos.getX());
                VarInts.writeInt(b, pos.getY());
                VarInts.writeInt(b, pos.getZ());
            }
            VarInts.writeUnsignedInt(b, p.chunkPositions.size());
            for (Vector2i pos : p.chunkPositions) {
                VarInts.writeInt(b, pos.getX());
                VarInts.writeInt(b, pos.getY());
            }
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, Resync p) {
            p.flags = b.readUnsignedByte();
            p.transitionId = VarInts.readUnsignedLong(b);
            p.blockPositions.clear();
            int blocks = readCount(b, Resync.MAX_BLOCKS);
            for (int i = 0; i < blocks; i++)
                p.blockPositions.add(
                        Vector3i.from(VarInts.readInt(b), VarInts.readInt(b), VarInts.readInt(b)));
            p.chunkPositions.clear();
            int chunks = readCount(b, Resync.MAX_CHUNKS);
            for (int i = 0; i < chunks; i++)
                p.chunkPositions.add(Vector2i.from(VarInts.readInt(b), VarInts.readInt(b)));
            validate(p);
        }

        private static int readCount(ByteBuf b, int max) {
            int count = VarInts.readUnsignedInt(b);
            if (count < 0 || count > max)
                throw new IllegalArgumentException("Too many positions in player resync");
            return count;
        }

        private static void validate(Resync p) {
            if (!p.hasValidPayload())
                throw new IllegalArgumentException("Invalid player resync payload");
        }
    }

    public static final class ActionResultsCodec implements BedrockPacketSerializer<ActionResults> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, ActionResults p) {
            validate(p.results);
            VarInts.writeUnsignedInt(b, p.results.size());
            for (ActionResult r : p.results) {
                VarInts.writeUnsignedLong(b, r.actionId());
                VarInts.writeUnsignedLong(b, r.transitionId());
                b.writeByte(r.status().id);
            }
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, ActionResults p) {
            int count = VarInts.readUnsignedInt(b);
            if (count < 1 || count > ActionResults.MAX_RESULTS)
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
            if (results.size() < 1 || results.size() > ActionResults.MAX_RESULTS)
                throw new IllegalArgumentException("Invalid action results count");
            results.forEach(ActionResultsCodec::validate);
        }

        private static void validate(ActionResult r) {
            if (r == null || r.actionId() <= 0 || r.transitionId() < 0 || r.status() == null)
                throw new IllegalArgumentException("Invalid action result entry");
        }
    }
}
