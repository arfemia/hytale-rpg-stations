package com.ziggfreed.rpgstations.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.codec.util.RawJsonReader;

/**
 * The world's saved intake queue ({@code Work.Intake.Link}): what waits for a worker's linked pile survives a restart
 * through the engine codec the world's resource file is read with, an entry never holds more than its pile's bound
 * (the rest is the caller's, to drop as ever), a worker waits on a bounded number of piles, and each worker's items
 * for one pile stay their own.
 */
class StationIntakeQueueTest {

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @Test
    void whatWaitsRoundTripsThroughTheEngineCodec() throws IOException {
        StationIntakeQueue queue = new StationIntakeQueue();
        queue.add(A, 10, 64, -20, "sawmill", "Mill", "Wood_Oak_Trunk", 30, 100);
        queue.add(A, 10, 64, -20, "sawmill", "Mill", "Wood_Birch_Trunk", 5, 100);
        queue.add(B, -3, 70, 8, "sawmill", "Mill", "Wood_Oak_Trunk", 12, 100);

        ExtraInfo info = new ExtraInfo();
        StationIntakeQueue restarted = StationIntakeQueue.CODEC.decode(StationIntakeQueue.CODEC.encode(queue, info),
                info);
        StationIntakeQueue.Waiting a = restarted.find(A, 10, 64, -20, "sawmill", "Mill");
        StationIntakeQueue.Waiting b = restarted.find(B, -3, 70, 8, "sawmill", "Mill");
        assertNotNull(a);
        assertNotNull(b);
        assertEquals(Map.of("Wood_Oak_Trunk", 30, "Wood_Birch_Trunk", 5), a.items());
        assertEquals(Map.of("Wood_Oak_Trunk", 12), b.items());
        assertEquals(2, restarted.entries().size());
    }

    @Test
    void aSavedEntryWithNoOwnerOrNothingWaitingIsDroppedOnRead() throws IOException {
        String saved = "{ \"Version\": 1, \"Waiting\": ["
                + " { \"Owner\": \"not-a-uuid\", \"X\": 1, \"Y\": 2, \"Z\": 3, \"Station\": \"sawmill\", \"Action\": \"Mill\","
                + "   \"Items\": { \"Wood_Oak_Trunk\": 4 } },"
                + " { \"Owner\": \"" + A + "\", \"X\": 1, \"Y\": 2, \"Z\": 3, \"Station\": \"sawmill\", \"Action\": \"Mill\","
                + "   \"Items\": { \"Wood_Oak_Trunk\": 0 } },"
                + " { \"Owner\": \"" + B + "\", \"X\": 1, \"Y\": 2, \"Z\": 3, \"Station\": \"sawmill\", \"Action\": \"Mill\","
                + "   \"Items\": { \"Wood_Oak_Trunk\": 7 } } ] }";
        StationIntakeQueue queue = StationIntakeQueue.CODEC.decodeJson(RawJsonReader.fromJsonString(saved),
                new ExtraInfo());
        assertEquals(1, queue.entries().size(), "only the readable entry with something waiting stays");
        assertEquals(7, queue.find(B, 1, 2, 3, "sawmill", "Mill").total());
    }

    @Test
    void aPileHoldsAtMostItsBoundAndTheRestIsTheCallers() {
        StationIntakeQueue queue = new StationIntakeQueue();
        assertEquals(80, queue.add(A, 0, 0, 0, "sawmill", "Mill", "Wood_Oak_Trunk", 80, 100));
        assertEquals(20, queue.add(A, 0, 0, 0, "sawmill", "Mill", "Wood_Birch_Trunk", 40, 100),
                "only what fits under the bound is kept");
        assertEquals(0, queue.room(A, 0, 0, 0, "sawmill", "Mill", 100));
        assertEquals(0, queue.add(A, 0, 0, 0, "sawmill", "Mill", "Wood_Oak_Trunk", 1, 100));
        assertEquals(100, queue.find(A, 0, 0, 0, "sawmill", "Mill").total());
        assertEquals(0, queue.add(B, 5, 5, 5, "sawmill", "Mill", "Wood_Oak_Trunk", 10, 0), "a bound of 0 keeps none");
        assertNull(queue.find(B, 5, 5, 5, "sawmill", "Mill"));
    }

    @Test
    void aWorkerWaitsOnABoundedNumberOfPiles() {
        StationIntakeQueue queue = new StationIntakeQueue();
        for (int i = 0; i < StationIntakeQueue.MAX_PILES_PER_OWNER; i++) {
            assertEquals(1, queue.add(A, i, 0, 0, "sawmill", "Mill", "Wood_Oak_Trunk", 1, 100));
        }
        assertEquals(0, queue.room(A, 999, 0, 0, "sawmill", "Mill", 100), "no new pile past the bound");
        assertEquals(99, queue.room(A, 0, 0, 0, "sawmill", "Mill", 100), "a pile already waited on keeps its room");
        assertEquals(100, queue.room(B, 999, 0, 0, "sawmill", "Mill", 100), "another worker is not counted");
    }

    @Test
    void twoWorkersOnOnePileKeepTheirOwnEntries() {
        StationIntakeQueue queue = new StationIntakeQueue();
        queue.add(A, 1, 1, 1, "sawmill", "Mill", "Wood_Oak_Trunk", 10, 100);
        queue.add(B, 1, 1, 1, "sawmill", "Mill", "Wood_Oak_Trunk", 4, 100);
        assertEquals(10, queue.find(A, 1, 1, 1, "sawmill", "Mill").total());
        assertEquals(4, queue.find(B, 1, 1, 1, "sawmill", "Mill").total());
        assertNull(queue.find(A, 1, 1, 1, "sawmill", "Other"), "another action at the block is another entry");
    }

    @Test
    void whatLandsLeavesItsEntryAndAnEmptyEntryGoes() {
        StationIntakeQueue queue = new StationIntakeQueue();
        queue.add(A, 2, 2, 2, "sawmill", "Mill", "Wood_Oak_Trunk", 10, 100);
        StationIntakeQueue.Waiting w = queue.find(A, 2, 2, 2, "sawmill", "Mill");
        w.take("Wood_Oak_Trunk", 4);
        assertEquals(6, w.total());
        queue.removeEmpty();
        assertFalse(queue.isEmpty());
        w.take("Wood_Oak_Trunk", 6);
        assertTrue(w.isEmpty());
        queue.removeEmpty();
        assertTrue(queue.isEmpty());
    }
}
