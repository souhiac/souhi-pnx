package dev.souhi.pnx.protocol;

import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacketHandler;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacketType;
import org.cloudburstmc.protocol.common.PacketSignal;

/** Base type for Souhi's private packets carried through PNX's native Bedrock codec. */
public abstract class SouhiPacket implements BedrockPacket {
    @Override
    public abstract SouhiPacket clone();

    @Override
    public final PacketSignal handle(BedrockPacketHandler handler) {
        return PacketSignal.HANDLED;
    }

    @Override
    public final BedrockPacketType getPacketType() {
        return BedrockPacketType.SCRIPT_CUSTOM_EVENT;
    }
}
