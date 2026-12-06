package com.ziggfreed.rpgstations.station;

/**
 * The PURE rule of {@code Work.Carry}: whether a session starting now carries the count of the worker's last session at
 * the same station and action. It does when that session counted something, ended no more than {@code withinSeconds}
 * ago, and the window is open (more than 0 seconds). A clock that ran backwards (an end in the future) carries nothing.
 */
final class StationCarry {

    private StationCarry() {
    }

    /** Does a count of {@code cycles}, ended at {@code endedAtMs}, carry into a session starting at {@code nowMs}? */
    static boolean carries(int cycles, long endedAtMs, long nowMs, int withinSeconds) {
        if (cycles <= 0 || withinSeconds <= 0 || endedAtMs > nowMs) {
            return false;
        }
        return nowMs - endedAtMs <= withinSeconds * 1000L;
    }
}
