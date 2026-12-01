package com.ziggfreed.rpgstations.station;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.codecs.array.ArrayCodec;
import com.hypixel.hytale.codec.codecs.map.MapCodec;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.event.events.player.PlayerConnectEvent;
import com.hypixel.hytale.server.core.plugin.PluginBase;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.rpgstations.util.Log;

/**
 * A worker's finds logs, saved WITH the player (never on a record an older release wrote): by log section id
 * (lower-cased), the last finds a station paid them, oldest first, each with the item, how many, and the odds the
 * pass held for it ({@link Find#NO_ODDS} when they could not be read). Bounded: every write goes through
 * {@link FindLogs#append} at the server's {@code Page.LogKeep}, so a log never grows past it. Written only by
 * {@link StationFinds} on the world thread of the worker's own world. Append a leaf, never rename one.
 * {@link #register} runs once at setup, before any world loads; {@link #install} attaches one to every player as
 * they connect.
 */
public final class StationFindsComponent implements Component<EntityStore> {

    /** The engine registry id; the persisted save key for this component. */
    public static final String REGISTRY_ID = "RpgStations:StationFinds";

    /** The save's {@code Version} leaf. */
    public static final int VERSION = 1;

    /** One find. */
    public static final class Find {

        /** The {@link #chance} of a find whose odds the pass could not read. */
        public static final double NO_ODDS = -1.0;

        @Nullable String item;
        int count;
        double chance = NO_ODDS;
        long atMs;

        public static final BuilderCodec<Find> CODEC = BuilderCodec.builder(Find.class, Find::new)
                .append(new KeyedCodec<>("Item", Codec.STRING), (f, v) -> f.item = v, f -> f.item).add()
                .append(new KeyedCodec<>("Count", Codec.INTEGER), (f, v) -> f.count = v, f -> f.count).add()
                .append(new KeyedCodec<>("Chance", Codec.DOUBLE), (f, v) -> f.chance = v, f -> f.chance).add()
                .append(new KeyedCodec<>("AtMs", Codec.LONG), (f, v) -> f.atMs = v, f -> f.atMs).add()
                .build();

        public Find() {
        }

        public Find(@Nonnull String item, int count, double chance, long atMs) {
            this.item = item;
            this.count = count;
            this.chance = chance;
            this.atMs = atMs;
        }

        @Nullable
        public String item() {
            return item;
        }

        public int count() {
            return count;
        }

        /** The chance, in percent, the pass held of paying this item at all, or {@link #NO_ODDS}. */
        public double chance() {
            return chance;
        }

        public long atMs() {
            return atMs;
        }

        public boolean hasOdds() {
            return chance >= 0.0;
        }
    }

    private static final Codec<Map<String, Find[]>> LOGS =
            new MapCodec<>(new ArrayCodec<>(Find.CODEC, Find[]::new), LinkedHashMap::new, false);

    @Nullable
    private static volatile ComponentType<EntityStore, StationFindsComponent> type;

    @Nonnull
    public static final BuilderCodec<StationFindsComponent> CODEC = BuilderCodec
            .builder(StationFindsComponent.class, StationFindsComponent::new)
            .versioned()
            .codecVersion(VERSION)
            .append(new KeyedCodec<>("Logs", LOGS), (c, v) -> c.logs = fromSaved(v), c -> toSaved(c.logs)).add()
            .build();

    private Map<String, List<Find>> logs = new LinkedHashMap<>();

    public StationFindsComponent() {
    }

    /** Register the component type, once at setup, before any world loads. Never throws. */
    @Nullable
    public static ComponentType<EntityStore, StationFindsComponent> register(
            @Nonnull ComponentRegistryProxy<EntityStore> registry) {
        try {
            type = registry.registerComponent(StationFindsComponent.class, REGISTRY_ID, CODEC);
            return type;
        } catch (Throwable t) {
            Log.warn("STATION could not register the finds log component: no find log is kept this boot", t);
            return null;
        }
    }

    /** Hang the connect hook that attaches one of these to every player's holder. */
    public static void install(@Nonnull PluginBase plugin) {
        plugin.getEventRegistry().register(PlayerConnectEvent.class, StationFindsComponent::onPlayerConnect);
    }

    /** The registered type, or null when registration has not run or failed. */
    @Nullable
    public static ComponentType<EntityStore, StationFindsComponent> getComponentType() {
        return type;
    }

    private static void onPlayerConnect(@Nonnull PlayerConnectEvent event) {
        try {
            ComponentType<EntityStore, StationFindsComponent> registered = type;
            if (registered != null) {
                event.getHolder().ensureAndGetComponent(registered);
            }
        } catch (Throwable t) {
            Log.warn("STATION could not attach the finds log", t);
        }
    }

    /** The finds of the log {@code sectionKey} names (any case), oldest first; empty when it has none. */
    @Nonnull
    public List<Find> log(@Nonnull String sectionKey) {
        List<Find> found = logs.get(sectionKey.trim().toLowerCase(Locale.ROOT));
        return found == null ? List.of() : List.copyOf(found);
    }

    /** Append {@code finds} to the log {@code sectionKey} names, keeping at most {@code keep} of the newest. */
    void append(@Nonnull String sectionKey, @Nonnull List<Find> finds, int keep) {
        String key = sectionKey.trim().toLowerCase(Locale.ROOT);
        logs.put(key, FindLogs.append(logs.getOrDefault(key, List.of()), finds, keep));
    }

    @Nonnull
    private static Map<String, List<Find>> fromSaved(@Nullable Map<String, Find[]> saved) {
        Map<String, List<Find>> out = new LinkedHashMap<>();
        if (saved != null) {
            for (Map.Entry<String, Find[]> entry : saved.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null) {
                    continue;
                }
                List<Find> list = new ArrayList<>();
                for (Find find : entry.getValue()) {
                    if (find != null && find.item != null && !find.item.isBlank() && find.count > 0) {
                        list.add(find);
                    }
                }
                out.put(entry.getKey().trim().toLowerCase(Locale.ROOT), list);
            }
        }
        return out;
    }

    @Nonnull
    private static Map<String, Find[]> toSaved(@Nonnull Map<String, List<Find>> logs) {
        Map<String, Find[]> out = new LinkedHashMap<>();
        for (Map.Entry<String, List<Find>> entry : logs.entrySet()) {
            out.put(entry.getKey(), entry.getValue().toArray(new Find[0]));
        }
        return out;
    }

    @Override
    public StationFindsComponent clone() {
        StationFindsComponent c = new StationFindsComponent();
        for (Map.Entry<String, List<Find>> entry : logs.entrySet()) {
            List<Find> copy = new ArrayList<>();
            for (Find f : entry.getValue()) {
                copy.add(new Find(f.item == null ? "" : f.item, f.count, f.chance, f.atMs));
            }
            c.logs.put(entry.getKey(), copy);
        }
        return c;
    }
}
