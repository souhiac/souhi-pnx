package dev.souhi.pnx.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.List;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.common.util.VarInts;
import org.junit.jupiter.api.Test;
import org.powernukkitx.network.NetworkConstants;

class PacketCodecRegistryTest {
    @Test
    void registersSouhiIdsWithoutReplacingTheNativeCodec() {
        BedrockCodec nativeCodec = NetworkConstants.CODEC;
        PacketCodecRegistry registry = new PacketCodecRegistry();
        var helper = nativeCodec.createHelper();

        for (int id : registry.packetIds()) {
            assertNull(
                    nativeCodec.getPacketDefinition(id),
                    "native packet ID 0x" + Integer.toHexString(id));
        }

        BedrockCodec extended = registry.extend(nativeCodec, helper);

        assertEquals(
                org.cloudburstmc.protocol.bedrock.data.PacketRecipient.BOTH,
                extended.getPacketDefinition(PermissionPacket.ID).getRecipient());
        assertTrue(registry.isInstalled(extended));
        assertFalse(registry.isInstalled(nativeCodec));
        assertEquals(nativeCodec.getProtocolVersion(), extended.getProtocolVersion());
        assertEquals(nativeCodec.getRaknetProtocolVersion(), extended.getRaknetProtocolVersion());
        for (int id : registry.packetIds()) {
            assertNotNull(extended.getPacketDefinition(id));
        }
        assertEquals(extended, registry.extend(extended, helper), "installation is idempotent");
    }

    @Test
    void roundTripsPocketMineFramesThroughTheNativeCodec() {
        BedrockCodec codec =
                new PacketCodecRegistry()
                        .extend(NetworkConstants.CODEC, NetworkConstants.CODEC.createHelper());
        var helper = codec.createHelper();
        String vector123 = "0000803f0000004000004040";
        String vector456 = "000080400000a0400000c040";
        // SouhiPM fixtures from tests/packet-pool.php and tests/backend-actions.php.
        List<String> fixtures =
                List.of(
                        "f80301750100",
                        "f903" + "00".repeat(20) + "01",
                        "fa03ac02010003",
                        "fa03ac020101100300",
                        "fa03ac020102100300" + vector123,
                        "fa03ac0201030300" + vector123 + vector456,
                        "fa03ac0201030301" + vector123 + vector456,
                        "fa03ac020104030005100004" + vector123 + vector456 + "01",
                        "fa03ac020105030000" + vector123,
                        "fb0301017700" + "00".repeat(20),
                        "fc030101",
                        "fd0301" + "00".repeat(12),
                        "fe0305000000",
                        "ff0301010000");

        for (String fixture : fixtures) {
            ByteBuf input = Unpooled.wrappedBuffer(ByteBufUtil.decodeHexDump(fixture));
            ByteBuf output = Unpooled.buffer();
            try {
                int id = VarInts.readUnsignedInt(input);
                var packet = codec.tryDecode(helper, input, id);
                assertFalse(input.isReadable(), "unread payload in " + fixture);

                VarInts.writeUnsignedInt(output, id);
                codec.tryEncode(helper, output, packet);
                assertEquals(fixture, ByteBufUtil.hexDump(output));
            } finally {
                input.release();
                output.release();
            }
        }
    }
}
