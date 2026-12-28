package dev.souhi.pnx.handler;

import static org.junit.jupiter.api.Assertions.*;

import dev.souhi.pnx.protocol.PlayerChangeWorldPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelChunkPacket;
import org.cloudburstmc.protocol.bedrock.packet.NetworkChunkPublisherUpdatePacket;
import org.cloudburstmc.protocol.bedrock.packet.SubChunkPacket;
import org.junit.jupiter.api.Test;

class TerrainOrderTest {
    @Test
    void directTerrainAlsoChecksTheWorldWithoutRecursingOnItsAnnouncement() {
        assertTrue(InternalPacketHandler.startsTerrain(new NetworkChunkPublisherUpdatePacket()));
        assertTrue(InternalPacketHandler.startsTerrain(new LevelChunkPacket()));
        assertTrue(InternalPacketHandler.startsTerrain(new SubChunkPacket()));
        assertFalse(InternalPacketHandler.startsTerrain(new PlayerChangeWorldPacket()));
    }
}
