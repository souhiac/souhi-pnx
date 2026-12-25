package dev.souhi.pnx.handler;

import static org.junit.jupiter.api.Assertions.*;

import dev.souhi.pnx.protocol.action.Hand;
import dev.souhi.pnx.protocol.action.UseItemAction;
import org.cloudburstmc.math.vector.Vector3f;
import org.junit.jupiter.api.Test;

class ActionProcessorTest {
    @Test
    void offhandAndCurrentSlotNeverSelectAnotherHotbarItem() {
        assertEquals(5, slot(Hand.OFF_HAND, 1));
        assertEquals(5, slot(Hand.OFF_HAND, -1));
        assertEquals(5, slot(Hand.MAIN_HAND, -1));
        assertEquals(1, slot(Hand.MAIN_HAND, 1));
        assertEquals(-2, slot(Hand.MAIN_HAND, -2));
    }

    @Test
    void invalidCoordinatesDoNotReachNativeTransactions() {
        assertTrue(ActionProcessor.finite(Vector3f.ZERO));
        assertFalse(ActionProcessor.finite(null));
        assertFalse(ActionProcessor.finite(Vector3f.from(Float.NaN, 0, 0)));
        assertFalse(ActionProcessor.finite(Vector3f.from(0, Float.POSITIVE_INFINITY, 0)));
        assertFalse(ActionProcessor.finite(Vector3f.from(0, 0, Float.NEGATIVE_INFINITY)));
    }

    private static int slot(Hand hand, int slot) {
        return ActionProcessor.resolveSlot(
                new UseItemAction(slot, hand, Vector3f.ZERO, Vector3f.ZERO), 5);
    }
}
