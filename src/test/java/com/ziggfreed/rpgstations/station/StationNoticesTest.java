package com.ziggfreed.rpgstations.station;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

/** {@link StationNotices}' pure rules: when a pile is dry, and which stops are the work's end. */
public class StationNoticesTest {

    @Test
    void aPileHoldingItsOwnOutputIsDryOnlyOnceNoInputIsLeft() {
        // One socket holding input and output alike, as the Sawmill's one pile of logs and planks does.
        assertTrue(StationNotices.inputLeft(Map.of("Log", 3, "Plank", 12), "Log"::equals), "logs left");
        assertFalse(StationNotices.inputLeft(Map.of("Log", 0, "Plank", 12), "Log"::equals), "only planks left");
        assertFalse(StationNotices.inputLeft(null, "Log"::equals), "an absent pile holds nothing");
    }

    @Test
    void onlyTheWorksOwnEndIsDone() {
        assertTrue(StationNotices.workEnded(StationService.StopReason.RITUAL_COMPLETE));
        assertTrue(StationNotices.workEnded(StationService.StopReason.OUT_OF_INPUTS));
        assertTrue(StationNotices.workEnded(StationService.StopReason.INPUTS_EXHAUSTED));
        assertFalse(StationNotices.workEnded(StationService.StopReason.PLAYER_EXIT), "the worker walking off");
        assertFalse(StationNotices.workEnded(StationService.StopReason.STEP_FAILED), "a failure");
    }
}
