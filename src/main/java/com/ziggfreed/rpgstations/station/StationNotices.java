package com.ziggfreed.rpgstations.station;

import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.common.proc.Procs;
import com.ziggfreed.common.proc.WorkNotice;
import com.ziggfreed.rpgstations.util.Log;

/**
 * The one place a station tells the player whose work it is that the work reached a point: the shared library's
 * WorkNotice moment ({@link Procs#workNotice}), which another mod answers (a chime, a compass mark) and this engine
 * shows nothing for. Four points, each raised by the one path it belongs to:
 * <ul>
 *   <li>{@code Cycle}: a worked cycle committed ({@link #cycleDone}, from the cycle's commit), with the pieces the
 *       station's queue still holds;</li>
 *   <li>{@code QueueLeft}: the same commit at a station whose sockets still hold pieces to work, with how many;</li>
 *   <li>{@code Done}: a session ended because its work came to its end, the ritual complete or the input used up
 *       ({@link #ended}, from the one stop funnel);</li>
 *   <li>{@code Empty}: an unattended settle worked a pile's last input ({@link #ranDry}), told to the pile's owner only
 *       while they stand in that world.</li>
 * </ul>
 * The work's id is the station's id (so a listener names the stations it hears), its block the station's. Off on the
 * settings' {@code Notices.Enabled}; every call is guarded and never throws into a session.
 */
final class StationNotices {

    private StationNotices() {
    }

    /** Is the engine telling anyone? The settings' switch. */
    static boolean on() {
        try {
            return SettingsCatalog.getInstance().current().noticesEnabled();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * A worked cycle of {@code s} committed: Cycle to its worker, then, when the station's queue still holds
     * {@code left} pieces, QueueLeft with that many.
     */
    static void cycleDone(@Nonnull StationSession s, @Nullable Store<EntityStore> store,
            @Nullable CommandBuffer<EntityStore> commandBuffer, int left) {
        if (store == null || s.ref == null || !s.ref.isValid() || !on()) {
            return;
        }
        tell(store, commandBuffer, s.ref, WorkNotice.CYCLE, s.stationId, left, s.blockX, s.blockY, s.blockZ);
        if (left > 0) {
            tell(store, commandBuffer, s.ref, WorkNotice.QUEUE_LEFT, s.stationId, left, s.blockX, s.blockY, s.blockZ);
        }
    }

    /** {@code s} stopped for {@code reason}: Done to its worker when the work came to its end. */
    static void ended(@Nonnull StationSession s, @Nonnull StationService.StopReason reason,
            @Nullable Store<EntityStore> store, @Nullable CommandBuffer<EntityStore> commandBuffer) {
        if (!workEnded(reason) || store == null || s.ref == null || !s.ref.isValid() || !on()) {
            return;
        }
        tell(store, commandBuffer, s.ref, WorkNotice.DONE, s.stationId, 0, s.blockX, s.blockY, s.blockZ);
    }

    /** PURE: does a stop for {@code reason} mean the work came to its end (not the worker leaving, nor a failure)? */
    static boolean workEnded(@Nonnull StationService.StopReason reason) {
        return reason == StationService.StopReason.RITUAL_COMPLETE
                || reason == StationService.StopReason.OUT_OF_INPUTS
                || reason == StationService.StopReason.INPUTS_EXHAUSTED;
    }

    /**
     * An unattended settle at {@code claim}'s block worked its pile: Empty to the pile's owner when no pile still holds
     * anything a conversion takes ({@code isInput}, the station's own input matcher), so a socket that holds its input
     * and its output alike (the Sawmill's one pile of logs and planks) reads dry only once its last input is worked,
     * while that owner stands in {@code world}. A settle that worked the last input is the one that tells, once.
     */
    static void ranDry(@Nonnull World world, @Nonnull StationCustodyClaim claim, @Nonnull Predicate<String> isInput,
            @Nullable CommandBuffer<EntityStore> commandBuffer) {
        if (!on()) {
            return;
        }
        for (String socketId : claim.pileIds()) {
            if (inputLeft(claim.pileItems(socketId), isInput)) {
                return;
            }
        }
        try {
            Ref<EntityStore> owner = ownerIn(world, claim.ownerId);
            if (owner == null) {
                return;
            }
            tell(world.getEntityStore().getStore(), commandBuffer, owner, WorkNotice.EMPTY, claim.stationId, 0,
                    claim.blockX, claim.blockY, claim.blockZ);
        } catch (Throwable t) {
            Log.warn("a station's notice that its pile ran dry failed: " + t);
        }
    }

    /** PURE: does {@code items} (a pile's item ids and counts) still hold a positive count of an input? */
    static boolean inputLeft(@Nullable Map<String, Integer> items, @Nonnull Predicate<String> isInput) {
        if (items == null) {
            return false;
        }
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            if (e.getValue() != null && e.getValue() > 0 && isInput.test(e.getKey())) {
                return true;
            }
        }
        return false;
    }

    /** The online player {@code ownerId} when they stand in {@code world}; null otherwise. */
    @Nullable
    private static Ref<EntityStore> ownerIn(@Nonnull World world, @Nonnull UUID ownerId) {
        PlayerRef player = Universe.get().getPlayer(ownerId);
        Ref<EntityStore> ref = player != null ? player.getReference() : null;
        if (ref == null || !ref.isValid() || ref.getStore() != world.getEntityStore().getStore()) {
            return null;
        }
        return ref;
    }

    private static void tell(@Nonnull Store<EntityStore> store, @Nullable CommandBuffer<EntityStore> commandBuffer,
            @Nonnull Ref<EntityStore> holder, @Nonnull WorkNotice kind, @Nullable String stationId, int left, int x,
            int y, int z) {
        try {
            Procs.workNotice(store, commandBuffer, holder, kind, stationId, left, x, y, z);
        } catch (Throwable t) {
            Log.warn("a station's work notice failed: " + t);
        }
    }
}
