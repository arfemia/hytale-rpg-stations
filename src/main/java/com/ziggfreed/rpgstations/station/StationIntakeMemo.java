package com.ziggfreed.rpgstations.station;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * What {@code Work.Intake} remembers per player so that a block break costs a player it cannot serve one map read: the
 * block keys of the piles they loaded at an action that authors an intake ({@link #remember}, bounded by
 * {@link #MAX_PILES}, oldest dropped first), and each such action's per-worker readings for them ({@link #cachedWithin}
 * by key: the action's {@code Within}, and its {@code Link} and {@code Waits} under their own keys; good for
 * {@link #WITHIN_TTL_MS}, so a change in what the worker's factors read shows within that long and never stays stale). A pile that
 * turns out empty, gone or someone else's is {@link #forget forgotten}, never one whose chunk is merely not loaded; a
 * player who leaves is {@link #forgetPlayer dropped whole}. Memory only: nothing is saved, and a restart rebuilds it the
 * next time the player presses a station they loaded (the linked pile is saved apart, {@link StationLinkComponent}).
 */
final class StationIntakeMemo {

    /** The most piles one player's memo holds (an anti-runaway bound, not a balance knob). */
    static final int MAX_PILES = 32;

    /** How long one action's {@code Within} reading stays good, in milliseconds. */
    static final long WITHIN_TTL_MS = 15_000L;

    private record Reading(int within, long atMs) {
    }

    private static final class Entry {
        final LinkedHashSet<String> piles = new LinkedHashSet<>();
        final Map<String, Reading> withinByAction = new ConcurrentHashMap<>();
    }

    private final Map<UUID, Entry> byPlayer = new ConcurrentHashMap<>();

    /** Remember a loaded pile (its block key) for {@code player}; the oldest goes when the memo is full. */
    void remember(@Nonnull UUID player, @Nonnull String blockKey) {
        Entry entry = byPlayer.computeIfAbsent(player, k -> new Entry());
        synchronized (entry.piles) {
            entry.piles.remove(blockKey);
            entry.piles.add(blockKey);
            while (entry.piles.size() > MAX_PILES) {
                entry.piles.remove(entry.piles.iterator().next());
            }
        }
    }

    /** Forget one pile (it emptied, is gone or is not the player's). */
    void forget(@Nonnull UUID player, @Nonnull String blockKey) {
        Entry entry = byPlayer.get(player);
        if (entry != null) {
            synchronized (entry.piles) {
                entry.piles.remove(blockKey);
            }
        }
    }

    /** Drop everything remembered of a player (they left). */
    void forgetPlayer(@Nonnull UUID player) {
        byPlayer.remove(player);
    }

    /** The piles remembered for {@code player}, oldest first; the shared empty list, with one map read, for none. */
    @Nonnull
    List<String> piles(@Nonnull UUID player) {
        Entry entry = byPlayer.get(player);
        if (entry == null) {
            return List.of();
        }
        synchronized (entry.piles) {
            return entry.piles.isEmpty() ? List.of() : new ArrayList<>(entry.piles);
        }
    }

    /** The {@code Within} last read for {@code player} at {@code actionKey}, or null when none is good at {@code nowMs}. */
    @Nullable
    Integer cachedWithin(@Nonnull UUID player, @Nonnull String actionKey, long nowMs) {
        Entry entry = byPlayer.get(player);
        Reading reading = entry != null ? entry.withinByAction.get(actionKey) : null;
        return reading != null && nowMs >= reading.atMs() && nowMs - reading.atMs() <= WITHIN_TTL_MS
                ? reading.within() : null;
    }

    /** Keep a fresh {@code Within} reading. */
    void putWithin(@Nonnull UUID player, @Nonnull String actionKey, int within, long nowMs) {
        Entry entry = byPlayer.computeIfAbsent(player, k -> new Entry());
        entry.withinByAction.put(actionKey, new Reading(within, nowMs));
    }
}
