package com.ziggfreed.rpgstations.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

/** The intake memo is what keeps a break cheap for a player it cannot serve: bounded, short-lived, dropped at logout. */
class StationIntakeMemoTest {

    private static final UUID P = UUID.randomUUID();

    @Test
    void aPlayerWithNothingRememberedReadsEmpty() {
        assertTrue(new StationIntakeMemo().piles(P).isEmpty());
    }

    @Test
    void theMemoIsBoundedAndDropsTheOldestFirst() {
        StationIntakeMemo memo = new StationIntakeMemo();
        for (int i = 0; i < StationIntakeMemo.MAX_PILES + 5; i++) {
            memo.remember(P, "w:" + i + ":0:0");
        }
        assertEquals(StationIntakeMemo.MAX_PILES, memo.piles(P).size());
        assertEquals("w:5:0:0", memo.piles(P).get(0));
    }

    @Test
    void aWithinReadingExpiresAndALeavingPlayerLosesEverything() {
        StationIntakeMemo memo = new StationIntakeMemo();
        memo.putWithin(P, "sawmill/mill", 64, 1_000L);
        assertEquals(64, memo.cachedWithin(P, "sawmill/mill", 1_000L + StationIntakeMemo.WITHIN_TTL_MS));
        assertNull(memo.cachedWithin(P, "sawmill/mill", 1_001L + StationIntakeMemo.WITHIN_TTL_MS));
        memo.remember(P, "w:1:2:3");
        memo.forgetPlayer(P);
        assertTrue(memo.piles(P).isEmpty());
        assertNull(memo.cachedWithin(P, "sawmill/mill", 1_000L));
    }

    @Test
    void aForgottenPileIsGone() {
        StationIntakeMemo memo = new StationIntakeMemo();
        memo.remember(P, "w:1:2:3");
        memo.forget(P, "w:1:2:3");
        assertTrue(memo.piles(P).isEmpty());
    }
}
