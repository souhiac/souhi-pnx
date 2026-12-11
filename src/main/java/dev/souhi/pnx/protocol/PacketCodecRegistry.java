package dev.souhi.pnx.protocol;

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
                            PermissionPacket.class,
                            PermissionPacket::new,
                            new PermissionPacket.Serializer(),
                            PermissionPacket.ID,
                            PacketRecipient.SERVER),
                    new Registration<>(
                            TeleportPacket.class,
                            TeleportPacket::new,
                            new TeleportPacket.Serializer(),
                            TeleportPacket.ID,
                            PacketRecipient.SERVER),
                    new Registration<>(
                            ActionPacket.class,
                            ActionPacket::new,
                            new ActionPacket.Serializer(),
                            ActionPacket.ID,
                            PacketRecipient.SERVER),
                    new Registration<>(
                            PlayerChangeWorldPacket.class,
                            PlayerChangeWorldPacket::new,
                            new PlayerChangeWorldPacket.Serializer(),
                            PlayerChangeWorldPacket.ID,
                            PacketRecipient.CLIENT),
                    new Registration<>(
                            PlayerWorldReadyPacket.class,
                            PlayerWorldReadyPacket::new,
                            new PlayerWorldReadyPacket.Serializer(),
                            PlayerWorldReadyPacket.ID,
                            PacketRecipient.BOTH),
                    new Registration<>(
                            PlayerPositionAckPacket.class,
                            PlayerPositionAckPacket::new,
                            new PlayerPositionAckPacket.Serializer(),
                            PlayerPositionAckPacket.ID,
                            PacketRecipient.CLIENT),
                    new Registration<>(
                            PlayerResyncPacket.class,
                            PlayerResyncPacket::new,
                            new PlayerResyncPacket.Serializer(),
                            PlayerResyncPacket.ID,
                            PacketRecipient.SERVER),
                    new Registration<>(
                            PlayerActionResultsPacket.class,
                            PlayerActionResultsPacket::new,
                            new PlayerActionResultsPacket.Serializer(),
                            PlayerActionResultsPacket.ID,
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
