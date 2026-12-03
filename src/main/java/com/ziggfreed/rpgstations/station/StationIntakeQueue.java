package com.ziggfreed.rpgstations.station;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.codecs.array.ArrayCodec;
import com.hypixel.hytale.codec.codecs.map.MapCodec;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.Resource;
import com.hypixel.hytale.component.ResourceType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.rpgstations.util.Log;

/**
 * The world's saved intake queue ({@code Work.Intake.Link}): what a worker broke for their linked pile while its chunk
 * was not loaded, waiting until it loads. A native world resource with its own save file (the world's {@code
 * resources} folder, saved with the world on the engine's own schedule and at shutdown), so it is no record an older
 * release wrote and it outlives the worker going offline and a restart. One entry per worker and pile (the block, and
 * the station and action it stood at), each a count per item id: a stack the intake keeps here is a plain one (no
 * metadata, its durability whole), so the item id and count are the whole of it. Bounded: an entry holds at most what
 * its pile's {@code Waits} reading allows, and a worker keeps at most {@link #MAX_PILES_PER_OWNER} entries a world.
 * Read and written only on the world's own thread. Append a leaf, never rename one.
 */
public final class StationIntakeQueue implements Resource<EntityStore> {

    /** The engine resource id, which is also the save file's name (so no character a file name cannot hold). */
    public static final String REGISTRY_ID = "RpgStationsIntakeQueue";

    /** The save's {@code Version} leaf. */
    public static final int VERSION = 1;

    /** The most piles one worker may have items waiting for in one world (an anti-runaway bound, not a balance knob). */
    static final int MAX_PILES_PER_OWNER = 32;

    /** What waits for one worker's pile. */
    public static final class Waiting {

        @Nullable String owner;
        int x;
        int y;
        int z;
        @Nullable String station;
        @Nullable String action;
        @Nonnull Map<String, Integer> items = new LinkedHashMap<>();

        private static final Codec<Map<String, Integer>> ITEMS =
                new MapCodec<>(Codec.INTEGER, LinkedHashMap::new, false);

        public static final BuilderCodec<Waiting> CODEC = BuilderCodec.builder(Waiting.class, Waiting::new)
                .append(new KeyedCodec<>("Owner", Codec.STRING), (w, v) -> w.owner = v, w -> w.owner).add()
                .append(new KeyedCodec<>("X", Codec.INTEGER), (w, v) -> w.x = v == null ? 0 : v, w -> w.x).add()
                .append(new KeyedCodec<>("Y", Codec.INTEGER), (w, v) -> w.y = v == null ? 0 : v, w -> w.y).add()
                .append(new KeyedCodec<>("Z", Codec.INTEGER), (w, v) -> w.z = v == null ? 0 : v, w -> w.z).add()
                .append(new KeyedCodec<>("Station", Codec.STRING), (w, v) -> w.station = v, w -> w.station).add()
                .append(new KeyedCodec<>("Action", Codec.STRING), (w, v) -> w.action = v, w -> w.action).add()
                .append(new KeyedCodec<>("Items", ITEMS), (w, v) -> w.items = counts(v), w -> new LinkedHashMap<>(w.items))
                .add()
                .build();

        public Waiting() {
        }

        Waiting(@Nonnull UUID owner, int x, int y, int z, @Nonnull String station, @Nonnull String action) {
            this.owner = owner.toString();
            this.x = x;
            this.y = y;
            this.z = z;
            this.station = station;
            this.action = action;
        }

        /** The worker the items are waiting for, or null for an unreadable entry. */
        @Nullable
        UUID ownerId() {
            try {
                return owner == null ? null : UUID.fromString(owner.trim());
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        /** How many items wait here in all. */
        int total() {
            long sum = 0;
            for (Integer n : items.values()) {
                sum += n == null ? 0 : Math.max(0, n);
            }
            return (int) Math.min(Integer.MAX_VALUE, sum);
        }

        /** The waiting counts by item id, in the order they came. */
        @Nonnull
        Map<String, Integer> items() {
            return items;
        }

        /** Take {@code count} of {@code itemId} out (it went somewhere); the item leaves the entry at 0. */
        void take(@Nonnull String itemId, int count) {
            Integer have = items.get(itemId);
            if (have == null || count <= 0) {
                return;
            }
            int left = have - count;
            if (left > 0) {
                items.put(itemId, left);
            } else {
                items.remove(itemId);
            }
        }

        boolean isEmpty() {
            return total() <= 0;
        }

        boolean isFor(@Nonnull UUID worker, int bx, int by, int bz, @Nonnull String stationId,
                @Nonnull String actionId) {
            return worker.equals(ownerId()) && x == bx && y == by && z == bz && station != null
                    && station.equalsIgnoreCase(stationId) && action != null && action.equalsIgnoreCase(actionId);
        }

        @Nonnull
        Waiting copy() {
            Waiting w = new Waiting();
            w.owner = owner;
            w.x = x;
            w.y = y;
            w.z = z;
            w.station = station;
            w.action = action;
            w.items = new LinkedHashMap<>(items);
            return w;
        }
    }

    @Nonnull
    public static final BuilderCodec<StationIntakeQueue> CODEC = BuilderCodec
            .builder(StationIntakeQueue.class, StationIntakeQueue::new)
            .versioned()
            .codecVersion(VERSION)
            .append(new KeyedCodec<>("Waiting", new ArrayCodec<>(Waiting.CODEC, Waiting[]::new)),
                    (q, v) -> q.waiting = fromSaved(v), q -> q.waiting.toArray(new Waiting[0]))
            .add()
            .build();

    @Nullable
    private static volatile ResourceType<EntityStore, StationIntakeQueue> type;

    @Nonnull
    private List<Waiting> waiting = new ArrayList<>();

    public StationIntakeQueue() {
    }

    /** Register the world resource, once at setup, before any world loads. Never throws. */
    @Nullable
    public static ResourceType<EntityStore, StationIntakeQueue> register(
            @Nonnull ComponentRegistryProxy<EntityStore> registry) {
        try {
            type = registry.registerResource(StationIntakeQueue.class, REGISTRY_ID, CODEC);
            return type;
        } catch (Throwable t) {
            Log.warn("STATION could not register the intake queue: a linked pile takes only while it is loaded "
                    + "this boot", t);
            return null;
        }
    }

    /** The registered type, or null when registration has not run or failed. */
    @Nullable
    public static ResourceType<EntityStore, StationIntakeQueue> getResourceType() {
        return type;
    }

    /** Nothing waits in this world. */
    boolean isEmpty() {
        return waiting.isEmpty();
    }

    /** Every entry, oldest first (a copy of the list; the entries are the live ones). */
    @Nonnull
    List<Waiting> entries() {
        return new ArrayList<>(waiting);
    }

    /** The entry for the worker's pile, or null. */
    @Nullable
    Waiting find(@Nonnull UUID worker, int x, int y, int z, @Nonnull String station, @Nonnull String action) {
        for (Waiting w : waiting) {
            if (w.isFor(worker, x, y, z, station, action)) {
                return w;
            }
        }
        return null;
    }

    /** How many piles the worker has items waiting for here. */
    int pilesOf(@Nonnull UUID worker) {
        int n = 0;
        for (Waiting w : waiting) {
            if (worker.equals(w.ownerId())) {
                n++;
            }
        }
        return n;
    }

    /**
     * How many more items may wait for the worker's pile under {@code max}: {@code max} less what already waits, and
     * 0 for a new pile once the worker waits on {@link #MAX_PILES_PER_OWNER} already.
     */
    int room(@Nonnull UUID worker, int x, int y, int z, @Nonnull String station, @Nonnull String action, int max) {
        if (max <= 0) {
            return 0;
        }
        Waiting w = find(worker, x, y, z, station, action);
        if (w == null) {
            return pilesOf(worker) >= MAX_PILES_PER_OWNER ? 0 : max;
        }
        return Math.max(0, max - w.total());
    }

    /**
     * Keep up to {@code count} of {@code itemId} waiting for the worker's pile, never past {@code max} in all for it;
     * answers how many were kept (the rest is the caller's, to drop as ever).
     */
    int add(@Nonnull UUID worker, int x, int y, int z, @Nonnull String station, @Nonnull String action,
            @Nonnull String itemId, int count, int max) {
        int kept = Math.min(Math.max(0, count), room(worker, x, y, z, station, action, max));
        if (kept <= 0) {
            return 0;
        }
        Waiting w = find(worker, x, y, z, station, action);
        if (w == null) {
            w = new Waiting(worker, x, y, z, station, action);
            waiting.add(w);
        }
        w.items.merge(itemId, kept, Integer::sum);
        return kept;
    }

    /** Drop an entry that has nothing left. */
    void removeEmpty() {
        waiting.removeIf(Waiting::isEmpty);
    }

    @Nonnull
    private static List<Waiting> fromSaved(@Nullable Waiting[] saved) {
        List<Waiting> out = new ArrayList<>();
        if (saved != null) {
            for (Waiting w : saved) {
                if (w != null && w.ownerId() != null && w.station != null && !w.station.isBlank()
                        && w.action != null && !w.action.isBlank()) {
                    w.items = counts(w.items);
                    if (!w.isEmpty()) {
                        out.add(w);
                    }
                }
            }
        }
        return out;
    }

    @Nonnull
    private static Map<String, Integer> counts(@Nullable Map<String, Integer> saved) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (saved != null) {
            for (Map.Entry<String, Integer> e : saved.entrySet()) {
                if (e.getKey() != null && !e.getKey().isBlank() && e.getValue() != null && e.getValue() > 0) {
                    out.merge(e.getKey(), e.getValue(), Integer::sum);
                }
            }
        }
        return out;
    }

    @Override
    public StationIntakeQueue clone() {
        StationIntakeQueue q = new StationIntakeQueue();
        for (Waiting w : waiting) {
            q.waiting.add(w.copy());
        }
        return q;
    }
}
