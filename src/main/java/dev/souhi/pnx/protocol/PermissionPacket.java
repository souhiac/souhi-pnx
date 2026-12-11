package dev.souhi.pnx.protocol;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketSerializer;

public final class PermissionPacket extends SouhiPacket {
    public static final int ID = 0x1F8;

    public String uuid = "";
    public PermissionType type = PermissionType.UPDATE;
    public final List<String> permissions = new ArrayList<>();

    @Override
    public PermissionPacket clone() {
        PermissionPacket p = new PermissionPacket();
        p.uuid = uuid;
        p.type = type;
        p.permissions.addAll(permissions);
        return p;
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

    static final class Serializer implements BedrockPacketSerializer<PermissionPacket> {
        @Override
        public void serialize(ByteBuf b, BedrockCodecHelper h, PermissionPacket p) {
            h.writeString(b, p.uuid);
            b.writeByte(p.type.id);
            h.writeArray(b, p.permissions, (buf, helper, value) -> helper.writeString(buf, value));
        }

        @Override
        public void deserialize(ByteBuf b, BedrockCodecHelper h, PermissionPacket p) {
            p.uuid = h.readString(b);
            p.type = PermissionType.fromId(b.readUnsignedByte());
            p.permissions.clear();
            h.readArray(b, p.permissions, (buf, helper) -> helper.readString(buf), 2048);
        }
    }
}
