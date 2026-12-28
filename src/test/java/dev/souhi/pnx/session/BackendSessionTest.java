package dev.souhi.pnx.session;

import static org.junit.jupiter.api.Assertions.*;

import dev.souhi.pnx.protocol.ActionPacket;
import java.util.UUID;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.junit.jupiter.api.Test;

class BackendSessionTest {
    private final BackendSession session = new BackendSession(UUID.randomUUID(), 7);

    @Test
    void explicitResyncReportsEvenAStationaryPlayer() {
        assertTrue(session.shouldPublish(Vector3f.ZERO, false));
        assertFalse(session.shouldPublish(Vector3f.ZERO, false));
        assertTrue(session.shouldPublish(Vector3f.ZERO, true));
        assertFalse(session.shouldPublish(Vector3f.ZERO, false));
        assertTrue(session.shouldPublish(Vector3f.from(1, 2, 3), false));
    }

    @Test
    void aCancelledLevelChangeDoesNotConsumeAnId() {
        assertFalse(session.matchesWorld(0, 9));
        assertTrue(session.matchesWorld(0, 7));
        assertEquals(0, session.transitionId());
        assertFalse(session.transitionPending());
    }

    @Test
    void consecutiveChangesOnlyAcceptTheLatestWorld() {
        session.announced(8, 1);
        assertTrue(session.transitionPending());
        assertFalse(session.shouldPublish(Vector3f.ZERO, true));
        session.announced(9, 2);
        assertFalse(session.matchesWorld(1, 8));
        assertFalse(session.matchesWorld(1, 9));
        assertFalse(session.matchesWorld(2, 8));
        assertTrue(session.matchesWorld(2, 9));
        assertFalse(session.completeTransition(1, 9));
        assertFalse(session.completeTransition(2, 8));
        assertTrue(session.transitionPending());
        assertTrue(session.completeTransition(2, 9));
        assertFalse(session.completeTransition(2, 9));
        assertTrue(session.shouldPublish(Vector3f.ZERO, false));
        assertFalse(session.expired(Long.MAX_VALUE));
    }

    @Test
    void transitionOutlivesTheProxyDeadlineWithoutPrematureRollback() {
        session.announced(8, 10);
        assertFalse(session.expired(15_000_000_010L));
        assertTrue(session.expired(20_000_000_010L));
        session.announced(9, 20_000_000_011L);
        assertFalse(session.expired(20_000_000_012L));
    }

    @Test
    void onlyTheMatchingNativePacketCanCompleteAnActionOnce() {
        var nativePacket = new InventoryTransactionPacket();
        var action = new ActionPacket();
        session.track(nativePacket, action);
        assertNull(session.take(new InventoryTransactionPacket()));
        assertSame(action, session.pending(nativePacket));
        assertSame(action, session.take(nativePacket));
        assertNull(session.take(nativePacket));
    }

    @Test
    void nativePacketFromPreviousWorldRemainsIdentifiable() {
        var oldPacket = new InventoryTransactionPacket();
        var newPacket = new InventoryTransactionPacket();
        var oldAction = new ActionPacket();
        session.track(oldPacket, oldAction);
        session.announced(9, 0);
        assertTrue(session.completeTransition(1, 9));
        var newAction = new ActionPacket();
        newAction.transitionId = session.transitionId();
        session.track(newPacket, newAction);
        assertFalse(session.matchesWorld(session.take(oldPacket).transitionId, 9));
        assertTrue(session.matchesWorld(session.take(newPacket).transitionId, 9));
    }

    @Test
    void actionSequenceSurvivesWorldChanges() {
        assertFalse(session.acceptActionId(0));
        assertTrue(session.acceptActionId(3));
        session.announced(8, 0);
        assertTrue(session.completeTransition(1, 8));
        assertFalse(session.acceptActionId(3));
        assertFalse(session.acceptActionId(2));
        assertTrue(session.acceptActionId(4));
    }
}
