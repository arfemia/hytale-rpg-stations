package com.ziggfreed.rpgstations.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.hypixel.hytale.codec.ExtraInfo;

/**
 * A worker's linked pile ({@code Work.Intake.Link}), saved with them: it survives a restart through the engine codec
 * the player's save is read with, loading the same pile again is no new link (nothing is told twice), and an ended
 * link reads as none.
 */
class StationLinkComponentTest {

    private static final String WORLD = "11111111-2222-3333-4444-555555555555";

    @Test
    void theLinkRoundTripsThroughTheEngineCodec() {
        StationLinkComponent link = new StationLinkComponent();
        assertFalse(link.isSet());
        assertTrue(link.linkTo(WORLD, -120, 64, 3000, "sawmill", "Mill"));
        ExtraInfo info = new ExtraInfo();
        StationLinkComponent restarted = StationLinkComponent.CODEC.decode(StationLinkComponent.CODEC.encode(link, info),
                info);
        assertTrue(restarted.isSet());
        assertTrue(restarted.isAt(WORLD, -120, 64, 3000));
        assertEquals("sawmill", restarted.station());
        assertEquals("Mill", restarted.action());
    }

    @Test
    void theSamePileIsNoNewLinkAndAnotherMovesIt() {
        StationLinkComponent link = new StationLinkComponent();
        assertTrue(link.linkTo(WORLD, 1, 2, 3, "sawmill", "Mill"));
        assertFalse(link.linkTo(WORLD, 1, 2, 3, "Sawmill", "mill"), "the same pile, any casing");
        assertTrue(link.linkTo(WORLD, 4, 2, 3, "sawmill", "Mill"), "another pile moves it");
        assertTrue(link.isAt(WORLD, 4, 2, 3));
        link.clear();
        assertFalse(link.isSet());
    }
}
