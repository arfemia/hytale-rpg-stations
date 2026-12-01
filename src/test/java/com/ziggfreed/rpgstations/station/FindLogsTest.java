package com.ziggfreed.rpgstations.station;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

/** A finds log keeps the newest entries and only ever appends: the bound a saved log must hold. */
class FindLogsTest {

    @Test
    void appendKeepsTheNewestAndDropsTheOldest() {
        List<Integer> log = FindLogs.append(List.of(1, 2, 3), List.of(4, 5), 4);
        assertEquals(List.of(2, 3, 4, 5), log);
    }

    @Test
    void appendNeverTouchesTheListItWasGiven() {
        List<Integer> before = List.of(1, 2);
        FindLogs.append(before, List.of(3), 2);
        assertEquals(List.of(1, 2), before);
    }

    @Test
    void aBurstLargerThanTheBoundKeepsOnlyTheNewest() {
        assertEquals(List.of(8, 9), FindLogs.append(List.of(), List.of(7, 8, 9), 2));
    }

    @Test
    void aBoundBelowOneStillKeepsOne() {
        assertEquals(List.of(3), FindLogs.append(List.of(1, 2), List.of(3), 0));
    }

    @Test
    void newestReadsNewestFirstAndNeverMoreThanAsked() {
        assertEquals(List.of(5, 4), FindLogs.newest(List.of(1, 2, 3, 4, 5), 2));
        assertEquals(List.of(), FindLogs.newest(List.of(1, 2), 0));
        assertEquals(List.of(2, 1), FindLogs.newest(List.of(1, 2), 10));
    }
}
