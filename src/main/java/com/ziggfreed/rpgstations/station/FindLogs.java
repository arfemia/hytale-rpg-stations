package com.ziggfreed.rpgstations.station;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;

/**
 * The rule of a worker's finds log, pure so it is tested with no engine: a log keeps the newest {@code keep} finds,
 * oldest first, and a write only ever appends. {@link StationFindsComponent} holds the saved lists.
 */
public final class FindLogs {

    private FindLogs() {
    }

    /**
     * {@code existing} with {@code additions} appended and the oldest dropped until at most {@code keep} remain
     * ({@code keep} below 1 keeps one). Never touches {@code existing}.
     */
    @Nonnull
    public static <T> List<T> append(@Nonnull List<T> existing, @Nonnull List<T> additions, int keep) {
        List<T> out = new ArrayList<>(existing.size() + additions.size());
        out.addAll(existing);
        out.addAll(additions);
        int limit = Math.max(1, keep);
        return out.size() <= limit ? out : new ArrayList<>(out.subList(out.size() - limit, out.size()));
    }

    /** The newest {@code count} of {@code log} (kept oldest first), newest first; empty when {@code count} is 0 or less. */
    @Nonnull
    public static <T> List<T> newest(@Nonnull List<T> log, int count) {
        List<T> out = new ArrayList<>();
        for (int i = log.size() - 1; i >= 0 && out.size() < Math.max(0, count); i--) {
            out.add(log.get(i));
        }
        return out;
    }
}
