package com.ziggfreed.rpgstations.station;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** {@link StationCarry}: when a session's count carries into the next one ({@code Work.Carry}). */
public class StationCarryTest {

    @Test
    void carriesInsideTheWindowAndNotPastIt() {
        assertTrue(StationCarry.carries(7, 1_000L, 61_000L, 60), "exactly at the window's edge carries");
        assertFalse(StationCarry.carries(7, 1_000L, 61_001L, 60), "a millisecond past it does not");
    }

    @Test
    void nothingCarriesWithoutACountOrAWindowOrFromTheFuture() {
        assertFalse(StationCarry.carries(0, 1_000L, 2_000L, 60), "a session that counted nothing");
        assertFalse(StationCarry.carries(7, 1_000L, 2_000L, 0), "a closed window (no talent)");
        assertFalse(StationCarry.carries(7, 5_000L, 2_000L, 60), "an end after now");
    }
}
