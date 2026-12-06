package com.ziggfreed.rpgstations.station;

import java.util.Locale;

import javax.annotation.Nullable;

import com.ziggfreed.common.track.TrackText;

/**
 * RPG Stations' own words in a pick's text ({@link TrackText#argSource}): an argument {@code "@station:LogKeep:<n>"}
 * binds {@code n}, or the finds the owner's {@code Page.LogKeep} lets a log keep when that is lower, as a number, so a
 * talent's line about a finds log never quotes more than the server keeps. Anything else it does not answer.
 */
public final class StationTextArgs {

    /** The prefix every sentinel of this class starts with. */
    public static final String PREFIX = "@station:";

    private StationTextArgs() {
    }

    /** Fill the seam; called once at setup. */
    public static void register() {
        TrackText.argSource(PREFIX, StationTextArgs::resolve);
    }

    /** {@code rest} is what follows the prefix: {@code LogKeep:<n>}. Null for any other word. */
    @Nullable
    static Object resolve(String rest) {
        String[] parts = rest.trim().split(":");
        if (parts.length != 2 || !"logkeep".equals(parts[0].trim().toLowerCase(Locale.ROOT))) {
            return null;
        }
        try {
            long shown = Long.parseLong(parts[1].trim());
            return Math.min(shown, (long) SettingsCatalog.getInstance().current().effectiveLogKeep());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
