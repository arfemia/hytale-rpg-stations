package com.ziggfreed.rpgstations.station;

import java.util.Locale;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.event.events.player.PlayerConnectEvent;
import com.hypixel.hytale.server.core.plugin.PluginBase;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.rpgstations.util.Log;

/**
 * A worker's linked pile ({@code Work.Intake.Link}), saved WITH the player (never on a record an older release
 * wrote): the world, the block and the station and action the pile stood at when they last loaded it by hand. One
 * link a worker; loading another pile at an action whose {@code Link} reads for them moves it, and the intake ends it
 * once it finds the station broken or no longer theirs ({@code StationService}); a station that runs empty stays
 * linked, and what they break next starts a new load in it. It is kept whatever the pile's chunk does, so a pile far
 * away stays linked while nobody is near it. Written only on the world thread of the worker's own world. Append a leaf,
 * never rename one. {@link #register} runs once at setup, before any world loads; {@link #install} attaches one to
 * every player as they connect.
 */
public final class StationLinkComponent implements Component<EntityStore> {

    /** The engine registry id; the persisted save key for this component. */
    public static final String REGISTRY_ID = "RpgStations:StationLink";

    /** The save's {@code Version} leaf. */
    public static final int VERSION = 1;

    @Nullable
    private static volatile ComponentType<EntityStore, StationLinkComponent> type;

    @Nonnull
    public static final BuilderCodec<StationLinkComponent> CODEC = BuilderCodec
            .builder(StationLinkComponent.class, StationLinkComponent::new)
            .versioned()
            .codecVersion(VERSION)
            .append(new KeyedCodec<>("World", Codec.STRING), (c, v) -> c.world = v, c -> c.world).add()
            .append(new KeyedCodec<>("X", Codec.INTEGER), (c, v) -> c.x = v == null ? 0 : v, c -> c.x).add()
            .append(new KeyedCodec<>("Y", Codec.INTEGER), (c, v) -> c.y = v == null ? 0 : v, c -> c.y).add()
            .append(new KeyedCodec<>("Z", Codec.INTEGER), (c, v) -> c.z = v == null ? 0 : v, c -> c.z).add()
            .append(new KeyedCodec<>("Station", Codec.STRING), (c, v) -> c.station = v, c -> c.station).add()
            .append(new KeyedCodec<>("Action", Codec.STRING), (c, v) -> c.action = v, c -> c.action).add()
            .build();

    @Nullable private String world;
    private int x;
    private int y;
    private int z;
    @Nullable private String station;
    @Nullable private String action;

    public StationLinkComponent() {
    }

    /** Register the component type, once at setup, before any world loads. Never throws. */
    @Nullable
    public static ComponentType<EntityStore, StationLinkComponent> register(
            @Nonnull ComponentRegistryProxy<EntityStore> registry) {
        try {
            type = registry.registerComponent(StationLinkComponent.class, REGISTRY_ID, CODEC);
            return type;
        } catch (Throwable t) {
            Log.warn("STATION could not register the linked pile component: no pile links this boot", t);
            return null;
        }
    }

    /** Hang the connect hook that attaches one of these to every player's holder. */
    public static void install(@Nonnull PluginBase plugin) {
        plugin.getEventRegistry().register(PlayerConnectEvent.class, StationLinkComponent::onPlayerConnect);
    }

    /** The registered type, or null when registration has not run or failed. */
    @Nullable
    public static ComponentType<EntityStore, StationLinkComponent> getComponentType() {
        return type;
    }

    private static void onPlayerConnect(@Nonnull PlayerConnectEvent event) {
        try {
            ComponentType<EntityStore, StationLinkComponent> registered = type;
            if (registered != null) {
                event.getHolder().ensureAndGetComponent(registered);
            }
        } catch (Throwable t) {
            Log.warn("STATION could not attach the linked pile", t);
        }
    }

    /** Is a pile linked (a world, a station and an action all saved)? */
    public boolean isSet() {
        return world != null && !world.isBlank() && station != null && !station.isBlank()
                && action != null && !action.isBlank();
    }

    /** Link the pile at the block; true when that changed the link (a pile other than the one linked). */
    boolean linkTo(@Nonnull String worldUuid, int blockX, int blockY, int blockZ, @Nonnull String stationId,
            @Nonnull String actionId) {
        boolean same = isSet() && isAt(worldUuid, blockX, blockY, blockZ)
                && station.equalsIgnoreCase(stationId) && action.equalsIgnoreCase(actionId);
        world = worldUuid;
        x = blockX;
        y = blockY;
        z = blockZ;
        station = stationId;
        action = actionId;
        return !same;
    }

    /** End the link. */
    void clear() {
        world = null;
        station = null;
        action = null;
        x = 0;
        y = 0;
        z = 0;
    }

    /** Is the linked pile the block in {@code worldUuid} at the coordinates? */
    boolean isAt(@Nonnull String worldUuid, int blockX, int blockY, int blockZ) {
        return world != null && world.toLowerCase(Locale.ROOT).equals(worldUuid.toLowerCase(Locale.ROOT))
                && x == blockX && y == blockY && z == blockZ;
    }

    @Nullable
    public String world() {
        return world;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    @Nullable
    public String station() {
        return station;
    }

    @Nullable
    public String action() {
        return action;
    }

    @Override
    public StationLinkComponent clone() {
        StationLinkComponent c = new StationLinkComponent();
        c.world = world;
        c.x = x;
        c.y = y;
        c.z = z;
        c.station = station;
        c.action = action;
        return c;
    }
}
