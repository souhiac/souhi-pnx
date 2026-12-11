package dev.souhi.pnx.protocol;

import java.util.ArrayList;
import java.util.List;
import org.cloudburstmc.math.vector.Vector2i;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;

/** Mutable packet payloads used by Cloudburst's packet factories. */
public final class Packets {
    public static final int PERMISSIONS = 0x1F8;
    public static final int TELEPORT = 0x1F9;
    public static final int ACTION = 0x1FA;
    public static final int CHANGE_WORLD = 0x1FB;
    public static final int WORLD_READY = 0x1FC;
    public static final int POSITION_ACK = 0x1FD;
    public static final int RESYNC = 0x1FE;
    public static final int ACTION_RESULTS = 0x1FF;

    private Packets() {}

    public static final class Permission extends SouhiPacket {
        public String uuid = "";
        public PermissionType type = PermissionType.UPDATE;
        public final List<String> permissions = new ArrayList<>();

        @Override
        public Permission clone() {
            Permission p = new Permission();
            p.uuid = uuid;
            p.type = type;
            p.permissions.addAll(permissions);
            return p;
        }
    }

    public enum PermissionType {
        ADD(0),
        UPDATE(1),
        REMOVE(2);
        public final int id;

        PermissionType(int id) {
            this.id = id;
        }

        public static PermissionType fromId(int id) {
            for (PermissionType value : values()) if (value.id == id) return value;
            throw new IllegalArgumentException("Unknown permission packet type " + id);
        }
    }

    public static final class Teleport extends SouhiPacket {
        public Vector3f position = Vector3f.ZERO;
        public float yaw;
        public float pitch;
        public boolean onGround;

        @Override
        public Teleport clone() {
            Teleport p = new Teleport();
            p.position = position;
            p.yaw = yaw;
            p.pitch = pitch;
            p.onGround = onGround;
            return p;
        }
    }

    public static final class Action extends SouhiPacket {
        public long actionId;
        public long transitionId;
        public ActionData action;

        @Override
        public Action clone() {
            Action p = new Action();
            p.actionId = actionId;
            p.transitionId = transitionId;
            p.action = action;
            return p;
        }
    }

    public sealed interface ActionData
            permits Hotbar, Attack, InteractEntity, UseItem, InteractBlock, ReleaseItem {}

    public record Hotbar(int slot) implements ActionData {}

    public record Attack(long runtimeEntityId, int hotbarSlot, Hand hand) implements ActionData {}

    public record InteractEntity(
            long runtimeEntityId, int hotbarSlot, Hand hand, Vector3f clickPosition)
            implements ActionData {}

    public record UseItem(
            int hotbarSlot, Hand hand, Vector3f playerPosition, Vector3f clickPosition)
            implements ActionData {}

    public record InteractBlock(
            int hotbarSlot,
            Hand hand,
            Vector3i blockPosition,
            int blockFace,
            Vector3f clickPosition,
            Vector3f playerPosition,
            int predictedResult)
            implements ActionData {}

    public record ReleaseItem(int hotbarSlot, Hand hand, int actionType, Vector3f headPosition)
            implements ActionData {}

    public enum Hand {
        MAIN_HAND,
        OFF_HAND
    }

    public static final class ChangeWorld extends SouhiPacket {
        public long transitionId;
        public String worldId = "";
        public int dimension;
        public Vector3f position = Vector3f.ZERO;
        public float yaw;
        public float pitch;

        @Override
        public ChangeWorld clone() {
            ChangeWorld p = new ChangeWorld();
            p.transitionId = transitionId;
            p.worldId = worldId;
            p.dimension = dimension;
            p.position = position;
            p.yaw = yaw;
            p.pitch = pitch;
            return p;
        }
    }

    public static final class WorldReady extends SouhiPacket {
        public long transitionId;
        public boolean acknowledged;

        @Override
        public WorldReady clone() {
            WorldReady p = new WorldReady();
            p.transitionId = transitionId;
            p.acknowledged = acknowledged;
            return p;
        }
    }

    public static final class PositionAck extends SouhiPacket {
        public long transitionId;
        public Vector3f position = Vector3f.ZERO;

        @Override
        public PositionAck clone() {
            PositionAck p = new PositionAck();
            p.transitionId = transitionId;
            p.position = position;
            return p;
        }
    }

    public static final class Resync extends SouhiPacket {
        public static final int INVENTORY = 1,
                ATTRIBUTES = 2,
                PLAYER_STATE = 4,
                BLOCKS = 8,
                CHUNKS = 16;
        public static final int MAX_BLOCKS = 16, MAX_CHUNKS = 4;
        private static final int ALL = INVENTORY | ATTRIBUTES | PLAYER_STATE | BLOCKS | CHUNKS;
        public int flags;
        public long transitionId;
        public final List<Vector3i> blockPositions = new ArrayList<>();
        public final List<Vector2i> chunkPositions = new ArrayList<>();

        public boolean hasValidPayload() {
            return transitionId >= 0
                    && flags != 0
                    && (flags & ~ALL) == 0
                    && blockPositions.size() <= MAX_BLOCKS
                    && chunkPositions.size() <= MAX_CHUNKS
                    && ((flags & BLOCKS) != 0) == !blockPositions.isEmpty()
                    && ((flags & CHUNKS) != 0) == !chunkPositions.isEmpty();
        }

        @Override
        public Resync clone() {
            Resync p = new Resync();
            p.flags = flags;
            p.transitionId = transitionId;
            p.blockPositions.addAll(blockPositions);
            p.chunkPositions.addAll(chunkPositions);
            return p;
        }
    }

    public static final class ActionResults extends SouhiPacket {
        public static final int MAX_RESULTS = 128;
        public final List<ActionResult> results = new ArrayList<>();

        @Override
        public ActionResults clone() {
            ActionResults p = new ActionResults();
            p.results.addAll(results);
            return p;
        }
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
}
