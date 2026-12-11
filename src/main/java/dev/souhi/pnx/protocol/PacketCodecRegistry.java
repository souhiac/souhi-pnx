package dev.souhi.pnx.protocol;

import dev.souhi.pnx.protocol.Packets.*;
import java.util.ArrayList;
import java.util.List;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketDefinition;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketSerializer;
import org.cloudburstmc.protocol.bedrock.data.PacketRecipient;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;

/** Adds Souhi packet definitions to a connection's native PNX codec. */
public final class PacketCodecRegistry {
    private final List<Registration<?>> registrations =
            List.of(
                    new Registration<>(
                            Permission.class,
                            Permission::new,
                            new PacketSerializers.PermissionCodec(),
                            Packets.PERMISSIONS,
                            PacketRecipient.SERVER),
                    new Registration<>(
                            Teleport.class,
                            Teleport::new,
                            new PacketSerializers.TeleportCodec(),
                            Packets.TELEPORT,
                            PacketRecipient.SERVER),
                    new Registration<>(
                            Action.class,
                            Action::new,
                            new PacketSerializers.ActionCodec(),
                            Packets.ACTION,
                            PacketRecipient.SERVER),
                    new Registration<>(
                            ChangeWorld.class,
                            ChangeWorld::new,
                            new PacketSerializers.ChangeWorldCodec(),
                            Packets.CHANGE_WORLD,
                            PacketRecipient.CLIENT),
                    new Registration<>(
                            WorldReady.class,
                            WorldReady::new,
                            new PacketSerializers.WorldReadyCodec(),
                            Packets.WORLD_READY,
                            PacketRecipient.BOTH),
                    new Registration<>(
                            PositionAck.class,
                            PositionAck::new,
                            new PacketSerializers.PositionAckCodec(),
                            Packets.POSITION_ACK,
                            PacketRecipient.CLIENT),
                    new Registration<>(
                            Resync.class,
                            Resync::new,
                            new PacketSerializers.ResyncCodec(),
                            Packets.RESYNC,
                            PacketRecipient.SERVER),
                    new Registration<>(
                            ActionResults.class,
                            ActionResults::new,
                            new PacketSerializers.ActionResultsCodec(),
                            Packets.ACTION_RESULTS,
                            PacketRecipient.CLIENT));

    public BedrockCodec extend(BedrockCodec current, BedrockCodecHelper helper) {
        if (isInstalled(current)) {
            return current;
        }
        BedrockCodec.Builder builder = current.toBuilder().helper(() -> helper);
        for (Registration<?> registration : registrations) {
            BedrockPacketDefinition<?> existing = current.getPacketDefinition(registration.id());
            if (existing != null) {
                throw new IllegalStateException(
                        "Souhi packet ID collision at 0x" + Integer.toHexString(registration.id()));
            }
            register(builder, registration);
        }
        return builder.build();
    }

    public boolean isInstalled(BedrockCodec codec) {
        return registrations.stream()
                .allMatch(
                        r -> {
                            BedrockPacketDefinition<?> byId = codec.getPacketDefinition(r.id());
                            BedrockPacketDefinition<?> byType = codec.getPacketDefinition(r.type());
                            return byId != null
                                    && byType != null
                                    && byId.getId() == r.id()
                                    && byType.getId() == r.id();
                        });
    }

    public List<Integer> packetIds() {
        List<Integer> ids = new ArrayList<>(registrations.size());
        registrations.forEach(value -> ids.add(value.id()));
        return List.copyOf(ids);
    }

    private static <T extends BedrockPacket> void register(
            BedrockCodec.Builder builder, Registration<T> r) {
        builder.registerPacket(r.factory(), r.serializer(), r.id(), r.recipient());
    }

    private record Registration<T extends BedrockPacket>(
            Class<T> type,
            java.util.function.Supplier<T> factory,
            BedrockPacketSerializer<T> serializer,
            int id,
            PacketRecipient recipient) {}
}
