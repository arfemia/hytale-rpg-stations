package com.ziggfreed.rpgstations.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * The pure rules of a custody heap: which further pieces a drained tally still counts, who may add a piece, and what
 * the block cap and the batch floor read. Custody is where items are lost, so the count rules are pinned.
 */
class StationCustodyHeapTest {

    private static final StationCustodyHeap.Allowance EIGHT = new StationCustodyHeap.Allowance(8, 1.0);

    private static Map<String, Integer> pile(String id, int n) {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put(id, n);
        return m;
    }

    @Test
    void aDrainLeavesTheStacksPastTheTallyAsTheConsumedOnes() {
        // 5 pieces: first + four extras; a drain took three, so the tally reads 2: one extra still stands.
        assertEquals(1, StationCustodyHeap.countedExtras(1, new int[] {1, 1, 1, 1}));
        assertEquals(4, StationCustodyHeap.countedExtras(4, new int[] {1, 1, 1, 1}));
        assertEquals(0, StationCustodyHeap.countedExtras(0, new int[] {1, 1}));
        assertEquals(0, StationCustodyHeap.countedExtras(-3, new int[] {1, 1}));
    }

    @Test
    void aFurtherPieceJoinsOnlyTheVeryItemAndOnlyUnderTheCeiling() {
        Map<String, Integer> two = pile("Weapon_Sword_Copper", 2);
        assertEquals(1, StationCustodyHeap.room(EIGHT, 1, "Weapon_Sword_Copper", two, 2, "Weapon_Sword_Copper", 1.0));
        assertEquals(0, StationCustodyHeap.room(EIGHT, 1, "Weapon_Sword_Copper", two, 2, "Weapon_Sword_Iron", 1.0));
        assertEquals(0, StationCustodyHeap.room(EIGHT, 1, "Weapon_Sword_Copper", two, 2, "Weapon_Sword_Copper", 2.0));
        assertEquals(0, StationCustodyHeap.room(EIGHT, 1, "Weapon_Sword_Copper", two, 2, "Weapon_Sword_Copper", null));
    }

    @Test
    void theHeapStopsAtItsMostAndNobodyWithoutAnAllowanceHeaps() {
        assertEquals(0, StationCustodyHeap.room(EIGHT, 1, "A", pile("A", 8), 8, "A", 1.0));
        assertEquals(1, StationCustodyHeap.room(EIGHT, 1, "A", pile("A", 7), 7, "A", 1.0));
        assertEquals(0, StationCustodyHeap.room(StationCustodyHeap.Allowance.NONE, 1, "A", pile("A", 1), 1, "A", 1.0));
        assertFalse(new StationCustodyHeap.Allowance(1, null).heaps());
        assertTrue(EIGHT.heaps());
    }

    @Test
    void aHeapOnlyGrowsOnAClassicOnePieceSocket() {
        assertEquals(0, StationCustodyHeap.room(EIGHT, 4, "A", pile("A", 1), 1, "A", 1.0));
    }

    @Test
    void aMixedPileIsNeverHeaped() {
        Map<String, Integer> mixed = pile("A", 1);
        mixed.put("B", 1);
        assertEquals(0, StationCustodyHeap.room(EIGHT, 1, "A", mixed, 2, "A", 1.0));
    }

    @Test
    void aHeapTakesOneBlockPlacementAndTheBatchCoversEveryPiece() {
        assertEquals(1, StationCustodyHeap.capUnits(8, 7));
        assertEquals(0, StationCustodyHeap.capUnits(0, 7));
        assertEquals(8, StationCustodyHeap.batchWithHeap(1, 8));
        assertEquals(12, StationCustodyHeap.batchWithHeap(12, 8));
        assertEquals(1, StationCustodyHeap.batchWithHeap(1, 0));
    }
}
