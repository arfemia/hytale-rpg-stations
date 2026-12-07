package com.ziggfreed.rpgstations.station;

import java.awt.Color;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.joml.Vector3d;
import org.joml.Vector3i;
import org.joml.Vector3f;

import com.hypixel.hytale.assetstore.AssetExtraInfo;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.ResourceType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.Direction;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.protocol.EntityPart;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.ItemResourceType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.OverlapBehavior;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.asset.type.item.config.ItemArmor;
import com.hypixel.hytale.server.core.asset.type.item.config.ItemTool;
import com.hypixel.hytale.server.core.asset.type.item.config.ItemToolSpec;
import com.hypixel.hytale.server.core.asset.type.item.config.ItemWeapon;
import com.hypixel.hytale.server.core.asset.type.itemanimation.config.ItemPlayerAnimations;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.entity.ItemUtils;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.ResourceQuantity;
import com.hypixel.hytale.server.core.inventory.container.CombinedItemContainer;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.inventory.transaction.ResourceSlotTransaction;
import com.hypixel.hytale.server.core.inventory.transaction.ResourceTransaction;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.RootInteraction;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.common.camera.CameraShakeService;
import com.ziggfreed.common.cast.ModelParticleService;
import com.ziggfreed.common.cast.ParticleLifetimes;
import com.ziggfreed.common.cast.WorldEvictors;
import com.ziggfreed.common.cast.WorldKeyedQueues;
import com.ziggfreed.common.cast.step.CastKernel;
import com.ziggfreed.common.codec.Rotation;
import com.ziggfreed.common.codec.Vec3;
import com.ziggfreed.common.codec.Vec3i;
import com.ziggfreed.common.effect.AppliedEffectTracker;
import com.ziggfreed.common.effect.NativeEffectUtil;
import com.ziggfreed.common.entity.HeldItemUtil;
import com.ziggfreed.common.entity.ItemReadings;
import com.ziggfreed.common.entity.PuppetNav;
import com.ziggfreed.common.entity.performer.PerformerReconciler;
import com.ziggfreed.common.feedback.Notify;
import com.ziggfreed.common.feedback.PickupMimic;
import com.ziggfreed.common.i18n.Msg;
import com.ziggfreed.common.i18n.NativeNames;
import com.ziggfreed.common.recipe.RecipeIndex;
import com.ziggfreed.common.interaction.NativeChainFire;
import com.ziggfreed.common.inventory.InventoryGrant;
import com.ziggfreed.common.factor.FactorFormula;
import com.ziggfreed.common.loot.FactorLookup;
import com.ziggfreed.common.loot.LootEngine;
import com.ziggfreed.common.loot.LootRef;
import com.ziggfreed.common.loot.StochasticCount;
import com.ziggfreed.common.progress.gate.GateSpec;
import com.ziggfreed.common.progress.gate.RefusalLines;
import com.ziggfreed.common.sound.Sound3D;
import com.ziggfreed.common.stats.condition.StationWork;
import com.ziggfreed.common.ui.hud.panel.HudRowDisplay;
import com.ziggfreed.common.ui.hud.panel.HudBarReading;
import com.ziggfreed.common.ui.hud.panel.HudPanels;
import com.ziggfreed.common.ui.rows.SummaryRow;
import com.ziggfreed.common.util.NumberFormatter;
import com.ziggfreed.common.playerdata.PlayerRecords;
import com.ziggfreed.common.world.BlockOps;
import com.ziggfreed.common.world.ChunkSections;
import com.ziggfreed.common.world.stash.BlockStash;
import com.ziggfreed.common.world.gather.DropReceivers;
import com.ziggfreed.common.world.stash.BlockStashes;
import com.ziggfreed.common.world.stash.StashPile;
import com.ziggfreed.rpgstations.api.EnhanceLine;
import com.ziggfreed.rpgstations.api.FactorContext;
import com.ziggfreed.rpgstations.api.StationContribution;
import com.ziggfreed.rpgstations.api.SummaryContext;
import com.ziggfreed.rpgstations.api.SummaryDecorateContext;
import com.ziggfreed.rpgstations.api.SummaryEnricher;
import com.ziggfreed.rpgstations.api.impl.FactorRegistryImpl;
import com.ziggfreed.rpgstations.api.impl.SummaryEnricherRegistryImpl;
import com.ziggfreed.rpgstations.asset.ActionDef;
import com.ziggfreed.rpgstations.asset.Contribution;
import com.ziggfreed.rpgstations.asset.ContributionScale;
import com.ziggfreed.rpgstations.asset.Custody;
import com.ziggfreed.rpgstations.asset.EffectRef;
import com.ziggfreed.rpgstations.asset.Ingredient;
import com.ziggfreed.rpgstations.asset.Presentation;
import com.ziggfreed.rpgstations.asset.RpgStationsSettingsAsset;
import com.ziggfreed.rpgstations.asset.StationAsset;
import com.ziggfreed.rpgstations.asset.StationStep;
import com.ziggfreed.rpgstations.i18n.RpgMsg;
import com.ziggfreed.rpgstations.interaction.StationUseInteraction;
import com.ziggfreed.rpgstations.loot.OutputItemResolver;
import com.ziggfreed.rpgstations.loot.StationLootEngine;
import com.ziggfreed.rpgstations.pages.PickerCategories;
import com.ziggfreed.rpgstations.pages.RpgStationPickerPage;
import com.ziggfreed.rpgstations.ui.StationSummaryHud;
import com.ziggfreed.common.inventory.PlayerAccess;
import com.ziggfreed.rpgstations.util.ItemDropUtil;
import com.ziggfreed.rpgstations.util.ItemGrantUtil;
import com.ziggfreed.rpgstations.util.Log;
import com.ziggfreed.rpgstations.util.OverflowChests;

/**
 * Session lifecycle + work loop for interactive stations.
 *
 * <p><b>State machine:</b> {@code IDLE -> STARTING -> WORKING -> STOPPING -> IDLE}. One entry
 * point ({@link #toggle}, from {@code interaction.StationUseInteraction} on the world thread),
 * one idempotent exit funnel ({@link #stop}). Every start-denial is a localized toast, never
 * an interaction {@code Failed}.
 *
 * <p><b>What this class owns, and what it deliberately does not.</b> It owns the whole ENGINE
 * (session machine, toggle/stop funnel, heartbeat, the Convert cycle transaction, swing/impact
 * scheduling, idle mode, the {@link #emitMoment} presentation choke point, durability drain,
 * mount calls) plus the standalone reward layer (the conditional-lootable engine and the
 * self-sufficient summary panel - {@link #rollCompletionLoot}, {@link #showSessionSummary} over
 * {@code loot.StationLootEngine} / {@code ui.StationSummaryHud}, with the per-cycle Roll pass living in
 * {@code StationStepHandlers}' Roll phase). It owns NO progression: {@link #onCycleCompleted}
 * fires {@code StationCycleCompletedEvent} carrying the running action's authored contributions,
 * already pre-scaled, plus the multiplier that was applied for display; whichever mod declared a
 * channel decides what a post means. Extra summary rows and cross-jar theming arrive the same way,
 * through the api's {@code SummaryEnricherRegistry} union.
 */
public final class StationService {

    /** Heartbeat cadence (terminate checks + hold refresh); the hold TTL is 2.5x this. */
    private static final long HEARTBEAT_MS = 1000L;

    static final long DEFAULT_CYCLE_MS = 5000L;
    private static final long DEFAULT_MAX_DURATION_MS = 600_000L;
    private static final double DEFAULT_MAX_MOVE_METERS = 0.5;
    private static final String DEFAULT_HOLD_EFFECT = "RPG_Station_Hold";

    /** Round-5 refinement 3: the "lucky grant" notification color (distinct from {@link #toast}'s plain YELLOW). */
    private static final Color GOLD = new Color(0xFFD700);

    /** The session-progress row's place in the shared HUD's left panel: near the top, while a session is live. */
    private static final int SESSION_ROW_ORDER = 0;

    /**
     * How long a stopped run's held HUD rows (the session row, its item rows, its lucky-find rows)
     * stay readable before they fade: long enough to read the final numbers, short enough that the
     * panel does not linger once nobody is working the station any more.
     */
    static final long SESSION_ROW_FADE_MS = 5000L;

    /** Words the session row's own number: "Cycles: {0}", not the panel's plain "+N" - a cycle count is not a gain. */
    private static final String SESSION_CYCLES_KEY = "rpgstations.ui.station.hud.cycles";

    /**
     * D-6: the enhance summary accent (design section 9.5, phase 2 round-7). The engine's OWN
     * durability row bakes this into its Message at composition ({@link #enhanceLedgerRows}); a
     * per-stat enhance row keeps the provider's own pre-styled color instead (the summary HUD's
     * {@code ENHANCE} case never recolors).
     */
    private static final Color ENHANCE_ROW_COLOR = Color.decode("#c9a2ff");

    /** Every teardown path a session can leave through; drives the localized stop toast. */
    public enum StopReason {
        PLAYER_EXIT, MOVED, DAMAGED, DIED, DISCONNECTED, WORLD_CHANGED, STATION_GONE,
        OUT_OF_INPUTS, INVENTORY_FULL, SESSION_CAP, FEATURE_DISABLED, SERVER_STOP, TOOL_CHANGED,
        /** The held tool broke from the opt-in durability drain. */
        TOOL_BROKEN,
        /**
         * A {@code station.step} program step threw, had no registered handler, or otherwise
         * failed to complete (design section 9.3's M4 fix: a step handler throw is guarded and
         * mapped HERE rather than propagating out of the per-world frame drain). New this leg -
         * the phase-1 implicit program never reaches it (its four steps cannot throw in a way the
         * pre-refactor inline code did not already catch), but any FUTURE authored step program
         * degrades to a clean session stop instead of a world-drain crash.
         */
        STEP_FAILED,
        /**
         * {@code Work.Looping: false}'s "one completed program run completes the SESSION" (design
         * 9.3, phase 2 leg E - the anvil's Enhance ritual): a non-repeating action's program
         * completed successfully; the session stops right here, non-silent (a real completion,
         * not a denial).
         */
        RITUAL_COMPLETE,
        /**
         * A Stamp step's {@code Stats} leaf clamped its roll to nothing (design 9.5: "a
         * fully-capped item stamps nothing, consumes nothing, and denies with a keyed toast") -
         * every authored cap ({@code Caps.Budgets[]}/{@code Caps.PerStat}) is
         * already saturated for this item. No reagents were consumed.
         */
        ENHANCE_CAPPED,
        /**
         * Repeat-while-inputs completed naturally (scope-2 wave 3, design 2.4): a REPEATING program
         * ({@code Work.Looping: true}) whose {@code Consume} phase found insufficient inputs at its
         * claimed source ends GRACEFULLY here (the fish exemplar's "repeats while fish remain"). A
         * real completion, non-silent, summary shows totals - distinct from {@link #OUT_OF_INPUTS}
         * (a NON-repeating program's material shortage) only in its toast wording.
         */
        INPUTS_EXHAUSTED,
        /**
         * A remote anchor block this session claimed was broken mid-program (scope-2 wave 3, design
         * 2.6): {@link StationCustodyBreakSystem} resolves the owning session via the generalized
         * anchor map and stops it here; every OTHER claimed anchor's custody auto-returns, the
         * broken block's custody drops at that block, the in-flight iteration refunds. Non-silent.
         */
        ANCHOR_LOST,
        /**
         * A {@code Walk} phase could not solve a path to its anchor when the walk step began
         * (scope-2 wave 3, design 2.3/2.6): mid-program the terrain/obstacles changed so the puppet
         * can no longer reach the anchor. A graceful localized stop, never a wedged program.
         */
        PATH_BLOCKED,
        /**
         * A {@code Required} BLOCK socket's world block vanished mid-session (the pot was broken
         * off the fire): the heartbeat re-checks every required block socket beside its block-gone
         * check and ends the session gracefully here - the same stop family as
         * {@link #ANCHOR_LOST} (the in-flight iteration refunds, standing custody follows the
         * normal hand-back/leave-it rule, block states reset through the one stop funnel).
         */
        SOCKET_LOST,
        /**
         * The multiblock shape around a pattern-activated station was broken mid-session
         * ({@code StationStructures}' HOLD re-walk failed): the station is about to revert to a
         * plain block, so every session working that anchor ends gracefully here - the same
         * present-player hand-back family as {@link #SOCKET_LOST} (the in-flight iteration
         * refunds, the stopping player's own piles hand back through the one stop funnel; whatever
         * remains drops at the block when the revert removes the stash).
         */
        STRUCTURE_LOST
    }

    private static final StationService INSTANCE = new StationService();

    private final WorldKeyedQueues<StationSession> sessionsByWorld = new WorldKeyedQueues<>("rpgstations-work");

    /**
     * Cues waiting out their {@code Presentation.DelayMs}, one queue per world (see
     * {@link #emitMoment}). Deliberately NOT session-scoped: the completion moment is emitted from
     * inside {@link #stop}, so a queue that died with the session could never deliver a delayed
     * completion cue. Drained at the top of {@link #tickFrameOnce}, ahead of the session loop and
     * its empty-queue early return, so the last session of a world can still land its own farewell.
     * The partition self-registers a {@link WorldEvictors} evictor, so an unloaded world drops its
     * queue with everything else.
     */
    private final WorldKeyedQueues<PendingMoment> pendingMomentsByWorld =
            new WorldKeyedQueues<>("rpgstations-moment");

    /**
     * The live entry count of each world's delayed-cue queue, maintained alongside
     * {@link #pendingMomentsByWorld} so the capacity gate is O(1). A
     * {@code ConcurrentLinkedQueue}'s own {@code size()} is a full traversal, not a counter, and the
     * gate runs on every delayed emit - one counter keeps that read free.
     *
     * <p>It is also the KEY registry for the world-wide sweeps: {@code WorldKeyedQueues} exposes
     * values but not worlds, and an entry exists here for exactly the worlds that have ever parked a
     * cue, so {@link #dropPendingMoments} walks only those. Kept honest at both ends - every removal
     * path decrements, and {@link #drainPendingMoments} resets a world whose queue it just emptied,
     * so no drift can accumulate into a permanently "full" world.
     */
    private final ConcurrentHashMap<World, AtomicInteger> pendingMomentCounts = new ConcurrentHashMap<>();

    /**
     * How many delayed cues one world may hold at once. A cue is small and short-lived (the shipped
     * delays are tens of milliseconds against a drain that runs every tick), so the ceiling exists
     * purely to bound a pathological authoring - a whole server's worth of sessions each authoring a
     * delay longer than its own cycle. Past it a cue plays IMMEDIATELY rather than queueing: the
     * offset is the first thing worth losing, and dropping the cue outright would silence the
     * station instead.
     */
    static final int MAX_PENDING_MOMENTS_PER_WORLD = 256;

    /**
     * One cue waiting out its delay: the ALREADY-RESOLVED presentation (the flair fold ran at
     * emit time, so a re-fold mid-wait can never change what was scheduled), its session, its
     * moment id, the position it plays at, and the millisecond it comes due.
     *
     * <p>The session reference is held deliberately, and may be a STOPPED one: a delayed completion
     * cue outlives its session by construction. Everything the playback reads off it
     * ({@code playerRef}/{@code ref}/{@code playerUuid}/{@code stationId}) stays readable after
     * {@link #stop}.
     */
    private record PendingMoment(@Nonnull StationSession session, @Nonnull String momentId,
                                 @Nullable Presentation presentation, @Nonnull Vector3d targetPos,
                                 long dueAtMs, @Nullable Ref<EntityStore> effectRef, @Nullable String effectId) {

        /** A parked cue: the resolved presentation, played at its due time. */
        PendingMoment(@Nonnull StationSession session, @Nonnull String momentId,
                @Nonnull Presentation presentation, @Nonnull Vector3d targetPos, long dueAtMs) {
            this(session, momentId, presentation, targetPos, dueAtMs, null, null);
        }

        /**
         * A parked REMOVAL: an effect the engine put on the worker's double with no expiry (the
         * double carries no stat map, so the engine's own effect timer never runs on it) comes off
         * at its due time. Rides the one cue queue so an effect's authored DurationMs and a cue's
         * DelayMs are kept by the same clock.
         */
        boolean isEffectRemoval() {
            return effectId != null;
        }
    }

    /**
     * Summary panels held open past their own lifetime, one queue per world (see
     * {@link #parkHeldSummary}). Same shape and the same reason as the delayed-cue partition above:
     * a held panel belongs to a session that has already stopped, so it cannot live on the session
     * object. Drained at the top of {@link #tickFrameOnce}, ahead of the session loop and its
     * empty-queue early return, so the last session of a world can still hand its panel back.
     */
    private final WorldKeyedQueues<HeldSummary> heldSummariesByWorld = new WorldKeyedQueues<>("rpgstations-summary");

    /**
     * One summary panel waiting for its worker to step away from where they finished: the panel's
     * generation token (what {@code StationSummaryHud.tryRelease} arms), the worker, and the spot
     * plus radius that count as "still there". Nothing here reads the session object - the session
     * is gone by the time this is parked.
     */
    private record HeldSummary(@Nonnull PlayerRef playerRef, @Nonnull Ref<EntityStore> ref,
                               @Nonnull UUID playerUuid, long generation,
                               double x, double y, double z, double radiusSq) {
    }
    private final ConcurrentHashMap<UUID, StationSession> byPlayer = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, UUID> byBlock = new ConcurrentHashMap<>();

    /**
     * The VOLATILE display-prop identity per custody block, keyed by the SAME
     * {@code "<worldUuid>:<x>:<y>:<z>"} block key {@link #byBlock} uses: the live prop entity's
     * {@code Ref} plus the {@code NetworkId} it was built with (per-world and never boot-stable,
     * which is exactly why neither may ride the persisted stash). The custody CONTENTS themselves
     * are chunk-persisted (ziggfreed-common's {@code BlockStashes} store) and resolved live per
     * touch ({@link #custodyClaimAt}) - this map carries only the presentation half, dropped on
     * unload/shutdown and respawned from the stash on the block's first touch after a restart
     * ({@link #respawnDisplayIfMissing}).
     */
    private final ConcurrentHashMap<String, DisplayHandle> displayByBlock = new ConcurrentHashMap<>();

    /**
     * One live display prop: the entity ref, the per-world network id press-F retrieval matches
     * on, and the {@code Display} group it was spawned with (the socket's own, or a step's
     * per-beat overlay over it), so a beat that asks for the look it already wears never
     * respawns it.
     */
    private record DisplayHandle(@Nonnull Ref<EntityStore> ref, @Nullable Integer networkId,
                                 @Nullable Custody.Display shown) {
    }

    /**
     * The live "this block is ACTIVELY BEING WORKED" block-state flip, one per player (a player runs
     * at most one session, and a session works at most one block at a time - a program's steps are
     * strictly sequential, so a second concurrent working block is unrepresentable by construction).
     * Written ONLY by {@link #enterWorkingState}/{@link #exitWorkingState}, never persisted -
     * a restart drops it, and the block's state settles against its persisted stash on the next
     * interaction. Empty for every station whose resolved {@code Custody.States.Working} is
     * unauthored, which is every pre-knob station.
     */
    private final ConcurrentHashMap<UUID, WorkingFlip> workingByPlayer = new ConcurrentHashMap<>();

    /**
     * One live Working flip: the block currently wearing its actively-working look, plus the anchor
     * id it was entered under (so the exit re-resolves the SAME {@code Custody} group that chose the
     * resting name), its already-parsed coordinates (so the exit never re-parses a blockKey), and
     * the state NAME it wears (the custody's Working name, or a step's own {@code State}), so a
     * later beat naming a different state re-flips the same block instead of being swallowed.
     */
    private record WorkingFlip(@Nonnull String blockKey, @Nullable String anchorId, int x, int y, int z,
                               @Nonnull String stateName) {
    }

    /**
     * The lazy per-block station index (scope-2 wave 3, gate m4, design 2.2): {@code blockKey ->
     * stationId} for every station block the engine has SEEN (an interaction warmed it, or a place
     * event registered it via the learned {@link #stationBlockItemToId} map). Anchor discovery
     * consults this FIRST (a cheap map scan), falling back to ONE bounded ring scan only when it
     * yields nothing. Populated opportunistically, removed on a block break; never persisted (a
     * freshly world-edited block is "seen" after any interaction, the honest documented contract).
     */
    private final ConcurrentHashMap<String, String> knownStationBlocks = new ConcurrentHashMap<>();

    /**
     * The {@code blockItemId(lowercased) -> stationId} map anchor discovery resolves an unseen block
     * against (the {@code PlaceBlockEvent} feed and the bounded ring scan both read it).
     *
     * <p>Filled from TWO sources. The AUTHORITATIVE one is {@link #seedStationBlockIndexFromAssets()},
     * which DERIVES the whole index from the native assets at every fold and once more post-load, so
     * a cold server (nobody has pressed F on anything yet) already knows every station block that
     * ships in any installed pack. The second is opportunistic LEARNING - the first interaction with
     * a given station block re-registers the same pair through
     * {@link #registerKnownStationBlock} - kept as harmless redundancy for a block whose
     * {@code Interactions.Use} the derivation could not walk (it re-writes an identical entry when
     * the derivation already covered it).
     */
    private final ConcurrentHashMap<String, String> stationBlockItemToId = new ConcurrentHashMap<>();

    /**
     * The multi-output picker's PENDING selection (selection wave, decision 50/56): {@code
     * playerUuid -> (blockKey, categoryId)}, written by the sneak+F picker's {@code onSelect}
     * callback and CONSUMED by the very next plain-F engage at the SAME block (the callback runs on
     * a page-event thread with no command buffer, so it cannot engage a session itself - it records
     * the choice, the player presses F to begin). Keyed by player so at most one pending choice
     * exists at a time; a choice for a DIFFERENT block than the one the player next engages is
     * ignored (blockKey mismatch) and overwritten by any newer selection. Consumed pending choices
     * become {@code StationSession.chosenOutputCategory}, which the conversion filter honors for the
     * whole session and which dies with the session ("cleared at stop"). Never persisted.
     */
    private final ConcurrentHashMap<UUID, PendingSelection> pendingByPlayer = new ConcurrentHashMap<>();

    /** One player's pending picker choice: the block it was made at + the chosen category id. */
    private record PendingSelection(@Nonnull String blockKey, @Nonnull String category) {
    }

    /**
     * The unattended pass's volatile index (decision 90): which blocks carry an
     * unattended-capable stash, plus the hydrate walk's visited-section markers. Fed from three
     * sources - a live stash write at an action authoring {@code Work.Unattended}, the per-world
     * hydrate walk over LOADED chunk sections, and lazy eviction when a visit finds the section
     * unloaded or the stash gone. The stashes themselves are chunk-persisted; this index is only
     * where the pass looks, rebuilt every boot by the hydrate walk.
     */
    private final UnattendedIndex unattendedIndex = new UnattendedIndex();

    /** Per-world next-run throttle for the unattended pass ({@code Limits.UnattendedIntervalMs}); world-keyed, evicted with the world. */
    private final ConcurrentHashMap<World, Long> unattendedNextRunAtMs = new ConcurrentHashMap<>();

    /** How many NOT-yet-hydrated sections one unattended pass may walk (an engine constant, not a knob). */
    static final int UNATTENDED_HYDRATE_SECTION_BUDGET = 64;

    /** How many missing display props one unattended pass may spawn per world (the hydrate prop budget). */
    static final int UNATTENDED_PROP_SPAWN_BUDGET = 32;

    private StationService() {
        // The counter map shadows pendingMomentsByWorld, which self-registers its own evictor, so it
        // needs the matching registration to drop an unloaded world's entry at the same moment.
        WorldEvictors.registerEvictor(pendingMomentCounts::remove);
        WorldEvictors.registerEvictor(unattendedNextRunAtMs::remove);
        WorldEvictors.registerEvictor(intakeQueueNextRunAtMs::remove);
    }

    @Nonnull
    public static StationService getInstance() {
        return INSTANCE;
    }

    /** Called once by the drain system when it registers, so the no-drainer warning stays silent. */
    public void attachDrainer() {
        sessionsByWorld.markDrainerAttached();
        pendingMomentsByWorld.markDrainerAttached();
        heldSummariesByWorld.markDrainerAttached();
    }

    public int activeCount() {
        return byPlayer.size();
    }

    // ==================== STARTING ====================

    /**
     * The one entry point (world thread, from {@code StationUseInteraction}). A re-press
     * while working is the primary exit; otherwise validate (each denial answered through the
     * one {@link StationRefusals} seam: notice + cue + event, repeat-throttled) and engage.
     * Never throws.
     */
    public void toggle(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
                       @Nonnull Player player, @Nonnull CommandBuffer<EntityStore> commandBuffer,
                       @Nonnull String stationId, int blockX, int blockY, int blockZ, boolean sneaking) {
        PlayerRef playerRef = PlayerAccess.playerRef(store, ref);
        if (playerRef == null) {
            return;
        }
        UUID playerUuid = playerRef.getUuid();
        if (playerUuid == null) {
            return;
        }
        StationSession existing = byPlayer.get(playerUuid);
        if (existing != null) {
            // A press of any kind while a session runs toggles it OFF (sneak included - crouch is
            // also the diegetic exit input, so a sneak+F over a running session ends it, never
            // re-opens a selection surface on top of it).
            stop(existing, StopReason.PLAYER_EXIT, store, commandBuffer);
            return;
        }
        // The refusal context for THIS press: every denial below answers through it (StationRefusals -
        // notice + cue + event, repeat-throttled), and it learns the world, station and action as
        // the press resolves them. A press that engages never touches it again.
        StationRefusals.Press press = StationRefusals.press(store, ref, playerRef, stationId, blockX, blockY, blockZ);

        // 1) Feature gate + catalog hit.
        if (!stationsEnabled()) {
            press.refuse("ui.station.locked");
            return;
        }
        StationAsset asset = StationCatalog.getInstance().getStation(stationId);
        if (asset == null) {
            Log.warn("STATION unknown station id '" + stationId + "' on block interaction");
            press.refuse("ui.station.locked");
            return;
        }

        UUID worldUuid = playerRef.getWorldUuid();
        String worldPrefix = StationAnchors.worldPrefix(String.valueOf(worldUuid));
        String blockKey = worldPrefix + blockX + ":" + blockY + ":" + blockZ;
        World world;
        try {
            world = WorldEvictors.worldOf(ref);
        } catch (Throwable t) {
            Log.warn("STATION could not resolve world for session start: " + t.getMessage());
            return;
        }
        press.world(world).station(asset);

        // Warm the lazy station index (scope-2 wave 3, gate m4): this interaction "sees" the primary
        // block, so a later anchor discovery elsewhere finds it (and learns its block item id -> id
        // mapping for place-event indexing + the bounded ring scan).
        registerKnownStationBlock(blockKey, asset.getId(), blockItemIdAt(world, blockX, blockY, blockZ));

        // 2) Action selection - BEFORE Requires, so the RIGHT action's own gate is the one checked.
        // A loaded claim already owned by this player commits to ITS OWN action (re-pressing F with
        // a different item held must never switch a ritual already in progress mid-flight);
        // otherwise the station's ordered Actions list is walked front to back. The claim is read
        // LIVE off the block's chunk-persisted stash, so a claim placed before a restart still
        // commits to its own action here.
        StationCustodyClaim preClaim = custodyClaimAt(world, blockX, blockY, blockZ);
        // Doneness first-touch settle: an expired ready window collapses BEFORE anything reads
        // the claim (the display respawn, the action commit, placement routing below), so what
        // this press sees and works with is the settled truth - the L4 first-touch posture.
        if (preClaim != null) {
            settleDonenessAt(world, preClaim, commandBuffer, playerRef, ref);
        }
        if (preClaim != null && !preClaim.isEmpty()) {
            // First touch after a restart: the stash survived but its display prop (volatile by
            // construction) did not - respawn it so the player SEES their placed materials. Runs
            // ahead of the ownership deny below on purpose: the prop is world truth, not
            // owner-private, so anyone's press re-materializes it.
            respawnDisplayIfMissing(preClaim, blockKey, commandBuffer);
        }
        // 1.5) The station page: a crouched press with an empty hand opens the readout of a worker who holds a
        // section of it (an extension's Page), before any action is chosen, so an empty table can be read too.
        if (sneaking && StationPageOpener.open(store, ref, player, playerRef, asset, preClaim, blockX, blockY, blockZ)) {
            return;
        }

        // The block's socket-satisfaction readings (rpgstations:socket_filled), computed ONCE per
        // press over EVERY action's sockets: a Block socket is world state at this block, so a
        // sibling action may honestly gate on it too (the cooking pit's Grill yields to Stew the
        // moment the pot is mounted). Selection and the engage gate below read the same snapshot.
        Map<String, Boolean> socketsFilled = socketsFilledAt(world, blockX, blockY, blockZ, asset, preClaim);
        String selectedActionId = (preClaim != null && !preClaim.isEmpty()
                && mayCommitToClaim(asset, preClaim, playerUuid))
                ? preClaim.actionId
                : selectActionForHeld(asset, player, playerRef, socketsFilled, preClaim);
        if (selectedActionId == null) {
            // Neither the claim nor the held item matched - before denying, recover the action
            // from the block's OWN persisted interaction-state name, so a Loaded block whose
            // stash is empty is not a permanent dead end for a player holding the right tool but
            // nothing matching held. Gate-aware like the held walk: a gated variant that shares its
            // base action's Loaded look yields to that action for a player its gate turns away.
            selectedActionId = firstAdmitted(asset, ActionResolver.selectActionsForBlockState(asset,
                    currentBlockStateName(world, blockX, blockY, blockZ)), playerRef, socketsFilled, preClaim);
        }
        if (selectedActionId == null) {
            press.refuse("ui.station.no_action");
            return;
        }
        ActionResolver.ResolvedAction action = ActionResolver.resolve(asset, selectedActionId);
        press.action(action);

        // 2.5) Requires gate (Permission + factor Conditions), ANDed: the STATION's own entry gate
        // AND the selected action's own. Neither defaults the other - an action that authors none is
        // gated by the station's alone, and vice versa. Selection above already preferred a
        // matching action whose own gate passes; this re-check is what actually DENIES (the
        // claim-commit path bypasses selection, and the station-level gate is only checked here).
        ItemStack gatePiece = gatePiece(preClaim, action);
        Message locked = requiresRefusal(asset.getRequires(), playerRef, asset, action, socketsFilled, gatePiece);
        if (locked == null) {
            locked = requiresRefusal(action.getRequires(), playerRef, asset, action, socketsFilled, gatePiece);
        }
        if (locked != null) {
            // The shared refusal line says what is missing (R606): a level, a season, a quest, a permission.
            press.refuse("ui.station.locked", RpgMsg.tr("ui.station.locked_why", locked));
            return;
        }

        // 2.6) Sneak+F selection surface (selection wave, decision 50/56, re-scoped by 64): an
        // EXPLICIT multi-output request that PRE-EMPTS the classic engage (never places into
        // custody, never starts work). Only fires on sneak, and only when the station derives 2+
        // output categories; otherwise (plain F, or a single-category station) it returns false and
        // the engage below runs unchanged. `preClaim` feeds decision 66's placed-material preview.
        if (sneaking && routeSneakSelection(store, ref, player, playerUuid, asset, action,
                preClaim, blockX, blockY, blockZ)) {
            return;
        }

        // 2.75) Placed-input custody (design section 9.4): a state-dependent F BEFORE the classic
        // engage flow - empty + a matching held stack places (or tops up); loaded + owner F falls
        // through to engage, sourcing the convert check from the claim instead of live inventory.
        // With authored SOCKETS the press routes to the first accepting Item socket in authored
        // order and each pile carries its own owner + share posture; without them the ONE
        // synthesized 'main' socket reproduces the classic single-pile behavior exactly.
        Custody custody = action.getCustody();
        List<Custody.ResolvedSocket> custodySockets =
                custody != null ? custody.effectiveSockets() : List.of();
        if (custody != null) {
            StationCustodyClaim claim = preClaim;
            boolean authoredSockets = custody.hasAuthoredSockets();
            if (!authoredSockets && claim != null && !claim.ownerId.equals(playerUuid)) {
                // The classic single-pile ownership gate, unchanged: a foreign claim denies even
                // placement. With authored sockets the per-pile share rules below decide instead.
                press.refuse("ui.station.occupied");
                return;
            }
            boolean loadedBefore = claim != null && claim.totalQuantity() > 0;
            if (loadedBefore && claim.ownerId.equals(playerUuid)) {
                intakeRemember(playerUuid, blockKey, action); // a loaded pile of theirs (Work.Intake's memo)
            }
            if (!loadedBefore) {
                // Self-heal: a Loaded block-state with a TRULY EMPTY stash behind it resets to
                // Empty here, idempotently. A non-empty stash never reaches this branch - custody
                // is chunk-persisted, so after a restart the surviving stash is what makes the
                // block's Loaded look CORRECT rather than stale.
                flipCustodyState(world, blockX, blockY, blockZ, custody, false);
            }
            // A heaping presser (Work.Heap) may still add a piece beside the one a full single-item station holds.
            StationCustodyHeap.Allowance heapAllowance = heapAllowanceOf(store, playerRef, asset, action);
            boolean roomLeft = claim == null || claim.totalQuantity() < custody.effectiveMaxQuantity()
                    || heapAllowance.heaps();
            StationCustody.PlacementDenial placeDenial = null;
            if (roomLeft) {
                InventoryComponent.Hotbar hotbarComp =
                        store.getComponent(ref, InventoryComponent.Hotbar.getComponentType());
                ItemStack heldForPlacement = hotbarComp != null ? hotbarComp.getActiveItem() : null;
                int heldMoved = 0;
                int foundMoved = 0;
                Custody.ResolvedSocket foundSocket = null;
                StationCustody.PlacementRoute heldRoute = routeStack(custodySockets, claim, playerUuid,
                        custody, asset, action, heldForPlacement, heapAllowance);
                placeDenial = heldRoute.denial();
                if (heldRoute.placed()) {
                    // Owner ceiling on stashes per chunk section (Settings.Limits
                    // .MaxStashesPerSection - the bound a per-section store can enforce). Checked
                    // HERE, at the placement itself, rather than at the top of the branch: only a
                    // press that would actually CREATE a stash counts against the ceiling, so a
                    // press with nothing acceptable to place keeps its own honest denial and an
                    // idle-capable station still falls through to practice. Topping up a stash
                    // that already stands adds no new record, so it is never denied and a player
                    // is never locked out of material they already placed.
                    if (claim == null && atStashCap(world, blockX, blockY, blockZ)) {
                        press.refuse("ui.station.storage_full");
                        return;
                    }
                    heldMoved = placeIntoCustody(store, ref, commandBuffer, world, blockKey, playerUuid, asset.getId(),
                            action.getActionId(), hotbarComp.getInventory(), hotbarComp.getActiveSlot(),
                            heldForPlacement, custody, heldRoute.socket(), heapAllowance, blockX, blockY, blockZ);
                }
                if (heldMoved <= 0 && hotbarComp != null && !custody.effectiveHeldOnly()) {
                    // R3 fix (directive 5's held-else-inventory ruling): the held slot didn't
                    // match (or nothing is held) - scan the rest of the inventory before denying,
                    // so matching material sitting unheld in the backpack is no longer invisible
                    // to placement. A HeldOnly custody never scans: what the player holds is the
                    // whole offer, so a press can never pull gear out of the bag unasked.
                    InventoryMatch found = findFirstCustodyMatchInInventory(store, ref, custody, custodySockets,
                            asset, action, hotbarComp.getActiveSlot(), claim, playerUuid, heapAllowance);
                    if (found != null) {
                        // Same ceiling, same reason, at the backpack-sourced placement site.
                        if (claim == null && atStashCap(world, blockX, blockY, blockZ)) {
                            press.refuse("ui.station.storage_full");
                            return;
                        }
                        foundMoved = placeIntoCustody(store, ref, commandBuffer, world, blockKey, playerUuid,
                                asset.getId(), action.getActionId(), found.container(), found.slot(), found.stack(),
                                custody, found.socket(), heapAllowance, blockX, blockY, blockZ);
                        foundSocket = found.socket();
                    }
                }
                PlacedPiece placed = placedPiece(heldMoved, heldRoute.socket(), foundMoved, foundSocket);
                if (placed.placed()) {
                    intakeRemember(playerUuid, blockKey, action);
                    intakeLinkOnLoad(store, ref, playerRef, asset, action, blockX, blockY, blockZ);
                    if (!loadedBefore) {
                        flipCustodyState(world, blockX, blockY, blockZ, custody, true);
                    }
                    // Unattended (decision 90): a live stash write at an action authoring
                    // Work.Unattended indexes the block for the sessionless pass, after the load is stamped
                    // with what it decided for unattended work (read of this loader).
                    boolean armedUnattended = stampUnattendedLoad(world, blockX, blockY, blockZ, store, playerRef,
                            asset, action, placed.socket());
                    registerUnattendedIfEnabled(blockKey, action);
                    // Work.LoadAll: a crouched press goes on loading every further piece the presser may.
                    if (sneaking) {
                        loadAll(store, ref, commandBuffer, world, blockKey, playerUuid, playerRef, asset, action,
                                custody, custodySockets, blockX, blockY, blockZ);
                    }
                    toast(playerRef, RpgMsg.tr(loadedBefore
                            ? "ui.station.custody.topped_up" : "ui.station.custody.placed"));
                    StationPageOpener.hintOnce(store, ref, playerRef, player, asset, action, claim);
                    if (armedUnattended) {
                        toast(playerRef, RpgMsg.tr("ui.station.custody.unattended"));
                    }
                    // The placed-piece preview (Custody.Preview): what the piece just placed will
                    // give back, named now, before any work starts, addressed to the socket it
                    // actually went into (held or backpack route alike, as placedPiece settles it).
                    if (custody.effectivePreview()) {
                        previewPlacedReturn(store, playerRef, player, asset, action, world, blockX, blockY, blockZ,
                                placed.socket());
                    }
                    return;
                }
                // An EMPTY station where nothing held or carried is accepted denies with the
                // honest reason NOW instead of falling through to the tool gate, whose "wrong
                // tool" toast would mislead (a held Food_Fish_Raw at the cutting board reads as a
                // dagger problem when the real issue is an unacceptable material). A LOADED
                // station falls through, and so does an idle-capable classic station
                // (empty-handed practice is a legitimate engage).
                // A Protected denial follows the same rule: at a loaded station the held piece
                // is judged as a TOOL by the engage gates below, never as input, so protecting a
                // trophy tool never locks its owner out of working with it.
                boolean stepsAuthored = action.getSteps() != null && action.getSteps().length > 0;
                StationAsset.Work workForIdle = action.getWork();
                boolean idleCapable = !stepsAuthored && workForIdle != null && workForIdle.getIdle() != null;
                String unplacedRefusal = unplacedPressRefusal(loadedBefore, idleCapable, authoredSockets, placeDenial);
                if (unplacedRefusal != null) {
                    press.refuse(unplacedRefusal);
                    return;
                }
            }
            // ENGAGE-side socket gates (authored sockets only; the degenerate custody's ownership
            // gate already ran above). A press that PLACED something returned already, so these
            // only ever deny a press that is genuinely trying to start work.
            if (authoredSockets) {
                // Share.Use: work would consume from a foreign non-empty pile without that
                // socket's Use grant - the classic occupied deny, relaxed per socket.
                Custody.ResolvedSocket useDenied = firstUseDeniedSocket(claim, custodySockets, playerUuid);
                if (useDenied != null) {
                    press.refuseNamed("ui.station.not_shared", useDenied.label());
                    return;
                }
                // Required sockets gate ENGAGE: an Item socket needs a non-empty pile, a Block
                // socket its matching world block.
                Custody.ResolvedSocket missing = firstRequiredSocketUnsatisfied(world, custodySockets, claim,
                        blockX, blockY, blockZ);
                if (missing != null) {
                    press.refuseNamed("ui.station.socket_missing", missing.label());
                    return;
                }
            }
            // Loaded but nothing more placed (topped out, or the held item does not match), or
            // an empty idle-capable station: fall through to engage below.
        }

        // 3) Exclusive occupancy - a property of the placed BLOCK, not of the job run at it.
        StationAsset.Work work = action.getWork();
        boolean exclusive = StationAsset.Block.effectiveExclusive(asset.getBlock());
        if (exclusive) {
            UUID occupant = byBlock.get(blockKey);
            if (occupant != null && !occupant.equals(playerUuid)) {
                press.refuse("ui.station.occupied");
                return;
            }
        }

        // 4) Held-tool gate: the ACTION's own Tool is THE gate, checked once here and re-checked for
        // identity every heartbeat. A null gate means no tool is required.
        StationAsset.Tool toolGate = action.getTool();
        if (!heldToolMatches(player, toolGate)) {
            press.refuse("ui.station.wrong_tool");
            return;
        }
        // 4b) Tool WEAR gate, orthogonal to the identity routes above and checked at ENGAGE only -
        // the per-heartbeat re-check stays about tool identity, so a session already running still
        // ends at breakage (TOOL_BROKEN) rather than at this threshold.
        if (toolGate != null && toolGate.hasDurabilityGate()
                && resolveHeldToolDurabilityPercent(player) < toolGate.getMinStartPercent()) {
            press.refuse("ui.station.tool_worn");
            return;
        }

        // 5) Viability: a Steps-authored action (no Recipe/Convert check applies) is runnable
        // exactly when its OWN Custody governs and already holds something (an ungoverned Steps
        // action, no Custody authored, is always runnable - nothing gates its engagement); a classic
        // Recipe-driven action runs the conversion selection (custody-sourced when Custody governs),
        // or idle practice when the action opts in.
        boolean stepsProgram = action.getSteps() != null && action.getSteps().length > 0;
        // The program this session will actually run (authored steps plus any extension
        // insertions). Read raw one line above for the FLAVOR decision on purpose - an extension
        // may add beats to a program, never conjure one - and merged from here down, so the
        // engage-time derivations below see exactly the steps the dispatch will walk.
        List<StationStep> programSteps = effectiveProgramSteps(asset, action);
        StationAsset.Work.Idle idleGroup = work != null ? work.getIdle() : null;
        boolean idleEnabled = !stepsProgram && idleGroup != null && idleGroup.effectiveEnabled();
        // Selection wave (decision 56): the pending picker choice made (sneak+F) at THIS block
        // becomes the session's chosen output category. PEEKED, never consumed, until the engage
        // below actually commits - a denied press must leave the selection standing, or the player
        // silently loses the category they picked and the next plain F mills the default instead.
        // Null = no choice (the byte-identical all-categories behavior); a stale choice for another
        // block is ignored by peekPendingCategory.
        String chosenCategory = peekPendingCategory(playerUuid, blockKey);
        ConversionCheck check;
        if (stepsProgram) {
            boolean runnable = custody == null || (preClaim != null && !preClaim.isEmpty());
            check = new ConversionCheck(runnable ? ConversionState.RUNNABLE : ConversionState.NO_INPUTS);
        } else {
            check = selectConversion(asset, action, player, custody != null ? preClaim : null,
                    custody != null, chosenCategory);
        }
        boolean startIdle = false;
        if (check.state == ConversionState.NO_INPUTS) {
            if (!idleEnabled) {
                press.refuse("ui.station.no_materials");
                return;
            }
            startIdle = true;
        }
        if (check.state == ConversionState.NO_ROOM) {
            press.refuse("ui.station.inventory_full");
            return;
        }

        // 5b) Owner ceiling on concurrent sessions in this world
        // (Settings.Limits.MaxSessionsPerWorld). Placed LAST among the denials on purpose: a press
        // that only loads material into a station starts no session and returns above, so a busy
        // world never blocks placement, and every reason specific to THIS press (wrong tool, no
        // materials, no room) is reported first rather than being masked by a server-wide one. It
        // also sits before the anchor claims below, so a denial here has nothing to roll back.
        // Unlimited by default: the check costs one null read until an owner sets it.
        if (atSessionCap(world)) {
            press.refuse("ui.station.server_busy");
            return;
        }

        // 6) Engage.
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        if (transform == null) {
            return;
        }
        Vector3d pos = transform.getPosition();

        // 6.1) Multi-station anchors (scope-2 wave 3, design 2.2): resolve + CLAIM every declared
        // anchor atomically (first-wins), self included. A deny leaves ZERO claims
        // (resolveAndClaimAnchors rolls back its own partial claims on every deny path); the only
        // engage return AFTER this point (seat-mount failure) releases them explicitly.
        AnchorResolution anchorRes = resolveAndClaimAnchors(world, worldUuid, playerUuid, action, programSteps,
                transform, store, blockX, blockY, blockZ, blockKey);
        if (anchorRes.denied()) {
            press.refuse(anchorRes.denyKey, anchorRes.denyToast);
            return;
        }
        Map<String, String> claimedAnchorBlocks = anchorRes.anchorBlocks;

        StationSession s = new StationSession();
        s.playerUuid = playerUuid;
        s.ref = ref;
        s.playerRef = playerRef;
        s.stationId = asset.getId();
        s.actionId = action.getActionId();
        s.chosenOutputCategory = chosenCategory;
        s.blockKey = blockKey;
        s.blockX = blockX;
        s.blockY = blockY;
        s.blockZ = blockZ;
        if (claimedAnchorBlocks != null) {
            s.anchorBlocks.putAll(claimedAnchorBlocks);
        }
        s.startBlockTypeId = blockTypeIdAt(world, blockX, blockY, blockZ);
        // The block-gone comparand (see StationAnchors#blockGone): the block's ITEM id, resolved
        // ONCE here and reused for the summary crest below - the raw id above is only the fallback
        // for a block with no containing Item at all.
        s.startBlockItemId = blockItemIdAt(world, blockX, blockY, blockZ);
        // The Required BLOCK sockets the heartbeat re-verifies (snapshotted, like every other
        // resolved config value). Empty for every socket-less action.
        s.requiredBlockSockets = requiredBlockSocketsOf(custodySockets);
        // The session-progress HUD row's fixed denominator: how many more cycles the resolved
        // conversion's pile could feed right now, read the SAME way the viability check just did
        // (custody or live inventory). Zero for a Steps-authored action or an idle start
        // (check.inputs is null either way): an idle start's fill then reads full throughout, and
        // a Steps program's fill follows its beats instead (seedSessionRow, notifySessionBeat).
        s.feedableCyclesAtStart = check.inputs != null
                ? (custody != null
                        ? feedableCyclesFromCustody(check.inputs, preClaim, custodySockets)
                        : feedableCyclesFromInventory(check.inputs, PlayerAccess.combinedBackpackStorageHotbar(player)))
                : 0;
        StationAsset.Identity identity = asset.getIdentity();
        String authoredIcon = identity != null ? identity.getIcon() : null;
        s.stationIconItemId = authoredIcon != null && !authoredIcon.isBlank()
                ? authoredIcon : s.startBlockItemId;
        s.originX = pos.x;
        s.originY = pos.y;
        s.originZ = pos.z;

        s.cycleMs = work != null && work.getCycleMs() != null && work.getCycleMs() > 0
                ? work.getCycleMs() : DEFAULT_CYCLE_MS;
        s.maxDurationMs = work != null && work.getMaxDurationMs() != null && work.getMaxDurationMs() > 0
                ? work.getMaxDurationMs() : DEFAULT_MAX_DURATION_MS;
        double maxMove = work != null && work.getMaxMoveMeters() != null && work.getMaxMoveMeters() > 0
                ? work.getMaxMoveMeters() : DEFAULT_MAX_MOVE_METERS;
        s.maxMoveSq = maxMove * maxMove;
        s.exclusive = exclusive;

        StationAsset.Hold hold = action.getHold();
        StationAsset.Hold.Mount mountGroup = hold != null ? hold.getMount() : null;
        boolean mounted = mountGroup != null;
        s.entityMountMode = mounted && mountGroup.isEntitySurface();
        s.seatMode = mounted && !s.entityMountMode;
        s.holdEffectId = hold != null && hold.getEffectId() != null && !hold.getEffectId().isBlank()
                ? hold.getEffectId() : DEFAULT_HOLD_EFFECT;
        s.interruptOnDamage = hold == null || hold.getInterruptOnDamage() == null || hold.getInterruptOnDamage();

        if (s.seatMode && !StationMountController.mount(ref, commandBuffer, blockX, blockY, blockZ, pos)) {
            // Release the anchor claims taken in 6.1 - this is the ONLY engage return after them.
            if (claimedAnchorBlocks != null) {
                for (Map.Entry<String, String> e : claimedAnchorBlocks.entrySet()) {
                    if (!ActionDef.Anchor.RESERVED_SELF.equalsIgnoreCase(e.getKey())
                            && !e.getValue().equals(blockKey)) {
                        byBlock.remove(e.getValue(), playerUuid);
                    }
                }
            }
            press.refuse("ui.station.seat_unavailable");
            return;
        }
        // Past the LAST engage denial: the session is committed, so the picker choice this engage
        // used is now genuinely spent and can be cleared. Every earlier return above leaves it
        // standing for the player's next press.
        if (chosenCategory != null) {
            clearPendingCategory(playerUuid, blockKey);
        }

        StationAsset.Hold.Mount.Entity entityGroup = s.entityMountMode ? mountGroup.getEntity() : null;
        s.entityDismountOnMove = entityGroup == null || entityGroup.effectiveDismountOnMove();
        if (s.entityMountMode) {
            // An entity mount always applies the hold effect + heartbeat snap-back to defeat the
            // native WASD-steers-the-anchor behavior (design 9.2).
            Ref<EntityStore> anchorRef = StationEntityMountController.spawnAnchor(commandBuffer, blockX, blockY, blockZ, entityGroup);
            boolean attached = anchorRef != null
                    && StationEntityMountController.attach(ref, anchorRef, commandBuffer, entityGroup);
            if (attached) {
                s.mountAnchorRef = anchorRef;
            } else {
                // Graceful degradation (fix round): the Entity-surface mount is a phase-2 spike
                // never verified in-game - a failure here must not brick the whole work loop.
                // Despawn whatever spawnAnchor already queued (it queues the entity BEFORE attach
                // can fail, so every failed press used to leak an orphan anchor) and fall back to
                // effect-mode (movement lock + hold effect - see the entityMountMode-now-false
                // read below), the same posture a station with no Mount group authored at all
                // gets, instead of denying the whole engage with a toast.
                if (anchorRef != null) {
                    StationEntityMountController.despawn(anchorRef, commandBuffer);
                }
                Log.warn("STATION entity mount unavailable for station '" + asset.getId() + "' action '"
                        + action.getActionId() + "' - falling back to effect-mode hold");
                s.entityMountMode = false;
            }
        }
        boolean effectivelyMounted = s.seatMode || s.entityMountMode;
        s.movementLock = (!effectivelyMounted && (hold == null || hold.getMovementLock() == null || hold.getMovementLock()))
                || s.entityMountMode;

        // Animation fields (s.emoteId in particular) MUST be assigned before the puppet
        // spawn+hide call below - StationPuppetController#spawnAndHide reads s.emoteId to
        // pre-seed the puppet's initial ActiveAnimationComponent (the render-guaranteed catch-up
        // mechanism for a viewer not yet tracking the puppet at spawn time). Assigning it AFTER
        // that call (the fix-round defect) left every fresh session's puppet with no initial
        // animation component at all.
        StationAsset.Animation animation = action.getAnimation();
        s.emoteId = animation != null ? animation.getEmoteId() : null;
        s.actionClip = animation != null ? animation.getActionClip() : null;
        // Round-8 step-synced swings: an authored Steps program whose steps author their own
        // Puppet.Clip drives the puppet ENTIRELY from those per-step-entry clips, so the generic
        // engage/swing puppet clip is suppressed for it (never double-fired on top). A non-stepped
        // session, or a stepped program with no step clips, keeps its one generic engage swing.
        s.stepProgramAuthorsClip = stepsProgram
                && StationStepDecisions.programAuthorsAnyStepClip(programSteps);

        // Puppet presentation (round-4 design, doc section 4.2): spawn + hide AFTER the mount
        // attach above - the puppet layers on WHATEVER hold/mount the real player already has
        // (seat, standing mount, or effect-mode movement lock), never replacing it. Non-fatal on
        // failure: s.puppetActive stays false and the session continues in-body.
        // Owner ceiling on live puppets in this world (Settings.Limits.MaxPuppetsPerWorld): past it
        // the session starts and runs exactly as normal, it just performs in the player's own body -
        // the same degradation a failed spawn already takes, so no engage is ever denied over
        // presentation.
        if (atPuppetCap(world)) {
            Log.fine("STATION puppet ceiling reached in world " + world.getName()
                    + " - this session performs in-body");
        } else {
            StationPuppetController.spawnAndHide(s, commandBuffer, world, action.getPuppet(), player);
        }
        // Performer orphan-reconcile at engage (seam wave decision 48/55): despawn any stale double
        // left AT THIS block by a prior crashed session (a persistent performer whose owner is not
        // the engaging player). Deferred one tick via world.execute so the native performer sweep
        // (forEachEntityParallel) runs OUTSIDE toggle's write-processing lock; the freshly spawned
        // own double is owned by the engaging player, so engageStale KEEPs it. Inert when no
        // performer identity component is registered or no orphan exists.
        reconcileStalePerformersAtEngage(world, store, s.playerUuid, s.blockKey);

        StationAsset.Camera camera = action.getCamera();
        boolean mountDefaultNoCamera = mounted && camera == null;
        s.cameraApplied = !mountDefaultNoCamera && (camera == null || camera.effectiveEnabled());
        s.cameraLocked = camera == null || camera.getLocked() == null || camera.getLocked();
        // Authoring Camera.Recipe at all IS the fixed-look opt-in: the preset names which
        // ServerCameraSettings combination applies, so a second boolean gating it could only ever
        // make an authored preset silently inert.
        s.faceBlock = s.cameraApplied && camera != null && camera.hasRecipe();
        s.cameraRecipe = camera != null ? camera.getRecipe() : null;
        // The action's own gate drives the heartbeat identity re-check and the wear drain.
        s.toolReq = toolGate;

        StationAsset.Tool.Durability durability = s.toolReq != null ? s.toolReq.getDurability() : null;
        s.durabilityPerSwing = StationToolScaling.resolvedDurabilityAmount(
                durability != null ? durability.getPerSwing() : null);
        s.durabilityPerCycle = StationToolScaling.resolvedDurabilityAmount(
                durability != null ? durability.getPerCycle() : null);
        s.wearLadder = durability != null ? durability.getLadder() : null;
        // The two per-worker readings an engage needs before the first cycle (the wear ladder for the swings
        // that land first, the classic loop's pace for the first cycle's length), off ONE snapshot built only when
        // either is in play.
        StationPacing.Composed classicPace = stepsProgram ? StationPacing.Composed.NONE : effectivePace(asset, action);
        StationStep.Repeat classicBatch = stepsProgram ? null : StationBatch.batchOf(null, action.getRecipe());
        s.startedAtMs = System.currentTimeMillis(); // the session's own clock, re-stamped at the commit below
        FactorLookup engageLookup = s.wearLadder != null || !classicPace.isNeutral() || classicBatch != null
                ? FactorRegistryImpl.getInstance().snapshotFor(buildFactorContext(s, store, player, action, 1))
                : null;
        s.wearScale = s.wearLadder != null && engageLookup != null
                ? ContributionScaling.multiplier(s.wearLadder, engageLookup::resolve) : ContributionScale.NEUTRAL_SCALE;
        // The progress row's denominator counts cycles at the worker's batch, as the pile will drain.
        s.cycleBatch = StationBatch.resolve(classicBatch, engageLookup);
        s.feedableCyclesAtStart = StationBatch.cyclesLeft(s.feedableCyclesAtStart, s.cycleBatch);
        // Work.Carry: a session started soon after the worker's last one here carries its cycle count on.
        s.carriedCycles = carriedCycles(s, work, store, player, action);
        // Work.Overflow: how far from the station a chest takes what the worker's bag cannot, read for them now.
        StationAsset.Work.Overflow overflow = work != null ? work.getOverflow() : null;
        s.overflowReach = overflow == null || overflow.getWithin() == null ? 0
                : countOf(overflow.getWithin(),
                        FactorRegistryImpl.getInstance().snapshotFor(buildFactorContext(s, store, player, action, 1)));

        StationAsset.Animation.Swing swing = animation != null ? animation.getSwing() : null;
        s.swingIntervalMs = swing != null && swing.getIntervalMs() != null && swing.getIntervalMs() > 0
                ? swing.getIntervalMs() : 0L;
        // The action's whole moment vocabulary, snapshotted once: every cue this session plays that
        // the engine has no more specific presentation for resolves against THIS map, so a mid-session
        // catalog re-fold can never swap a moment out from under a running run.
        s.moments = action.getMoments();

        // The recipe-level Doneness default, snapshotted like every other resolved config value.
        // The conversion-level altitude folds per settled row where a caller knows one; an
        // authored program's custody produce runs no conversion, so the recipe default IS its
        // window. Null when the recipe authors none - the doneness path then costs this session
        // nothing per heartbeat.
        StationAsset.Recipe recipeForDoneness = action.getRecipe();
        s.doneness = recipeForDoneness != null
                ? StationAsset.Doneness.resolve(null, recipeForDoneness.getDoneness()) : null;

        s.idleEnabled = idleEnabled;
        s.idleCycleMs = StationToolScaling.resolvedIdleCycleMs(
                idleGroup != null ? idleGroup.getCycleMs() : null, s.cycleMs);
        s.idleFraction = StationToolScaling.resolvedIdleFraction(
                idleGroup != null ? idleGroup.getFraction() : null);
        s.idleMode = startIdle;

        long now = System.currentTimeMillis();
        s.startedAtMs = now;
        s.nextHeartbeatAtMs = now + HEARTBEAT_MS;
        // Instant dispatch for a non-repeating authored Steps program (maintainer-approved,
        // round-7 D77): a ritual-shaped action (Work.Looping: false, e.g. the anvil's Enhance)
        // has exactly ONE program run to make, so waiting a full CycleMs before ever attempting
        // it is pure latency with no gameplay purpose - fire the first (and only) cycle
        // immediately at engage. A REPEATING program (the sawmill's classic loop, or any
        // Looping: true steps program) keeps the existing CycleMs pre-delay unchanged; idle mode
        // never applies to a Steps program (idleEnabled is forced false above), so this never
        // races s.idleMode's own cadence.
        boolean instantFirstDispatch = stepsProgram && work != null && !work.effectiveLooping();
        // A classic loop's first cycle runs at the worker's pace (Pace reaches the loop interval, not only paced
        // beats); idle practice keeps its own cadence.
        long firstCycleMs = s.idleMode || engageLookup == null ? s.cycleMs
                : StationPacing.scaleMs(s.cycleMs, StationPacing.multiplier(classicPace, engageLookup::resolve));
        s.nextCycleAtMs = instantFirstDispatch ? now : now + (s.idleMode ? s.idleCycleMs : firstCycleMs);
        s.nextSwingAtMs = now + s.swingIntervalMs;

        byPlayer.put(playerUuid, s);
        // CommonLib reads the worker's grants bound to working at this station now, not on its holder pass's next
        // tick, so the first cycle (a ritual dispatches on the very next frame tick) already reads them in its pace.
        StationWork.workChanged(store, ref);
        if (exclusive) {
            byBlock.put(blockKey, playerUuid);
        }
        sessionsByWorld.queueFor(world).offer(s);
        // Whoever presses in for another run is working, not reading the last run's totals: a panel
        // held for them here gets its timed lifetime back and fades while this session runs.
        releaseHeldSummary(playerUuid, world);
        // The session-progress row, seeded before the first cycle ever lands (empty for a Steps
        // program, whose fill counts its beats).
        seedSessionRow(s, programSteps.size());

        // Actively-working block state (Custody.States.Working) for the CLASSIC convert loop: an
        // implicit-program session has no authored step to light its block on entry, and its first
        // conversion only commits a full CycleMs from now - but that whole CycleMs IS the work (the
        // cooking fire's 2500ms cook time), so the block must burn from engage rather than a cycle
        // late. An authored Steps program deliberately does NOT light here (its first step is a
        // load/walk beat, not work - it lights per-step instead), and idle practice mode converts
        // nothing so it never lights. No-op unless the resolved Custody authors a Working name.
        if (!stepsProgram && !s.idleMode) {
            enterWorkingState(s, null);
        }

        StationHoldController.applyHold(s, store);
        StationHoldController.applyCamera(s);
        // Puppet presentation (design 4.3): supersedes the seatMode-gated real-player emote
        // entirely - the puppet has no sit pose to fight, so it always plays its own loop clip
        // regardless of which mount/hold the (now possibly hidden) real player has. Round-8: the
        // generic engage loop is SUPPRESSED for a stepped program whose steps author their own
        // Puppet.Clip (s.stepProgramAuthorsClip) - the per-step-entry clips are the sole animation
        // driver there, so an engage loop would double-fire on top of the first step's entry clip.
        if (s.puppetActive) {
            if (!s.stepProgramAuthorsClip) {
                StationPuppetController.playLoop(s, store, player);
            }
        } else if (!s.seatMode) {
            StationHoldController.playEmote(s, store);
        }

        StationEvents.fireSessionStarted(store, s.playerRef, s.playerUuid, s.sessionId, s.stationId,
                s.actionId, s.blockX, s.blockY, s.blockZ, s.idleMode);

        toast(playerRef, RpgMsg.tr("ui.station.start", stationNameMsg(asset)).color(Color.WHITE));

        if (s.idleMode) {
            toast(playerRef, RpgMsg.tr("ui.station.practice"));
        }
    }

    // ==================== WORKING (frame drain) ====================

    /**
     * Tick this world's active sessions once. Called once per world per frame by
     * {@code StationFrameSystem} (extends {@code AbstractWorldFrameSystem}).
     */
    public void tickFrameOnce(@Nonnull World world, @Nonnull Store<EntityStore> store,
                              @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        // Delayed presentation cues FIRST, and outside the session-empty early return below: a
        // completion moment is emitted from inside stop(), so its cue routinely outlives both its
        // own session and, when it was the world's last one, the whole session queue.
        drainPendingMoments(world, store);
        // Held summary panels ride the same per-world drain, and for the same reason: the panel of
        // a run that ended by itself outlives its session, waiting out a worker who may be away
        // from the keyboard entirely.
        drainHeldSummaries(world, store);
        // The unattended pass (decision 90) rides the same per-world drain, ALSO outside the
        // session-empty early return - its whole point is stations working while nobody holds a
        // session. Throttled per world inside.
        tickUnattended(world, commandBuffer);
        // The intake queue (Work.Intake.Link) rides beside it: what waits for a linked pile goes in once its chunk loads.
        tickIntakeQueue(world, store, commandBuffer);
        ConcurrentLinkedQueue<StationSession> sessions = sessionsByWorld.peek(world);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        Iterator<StationSession> it = sessions.iterator();
        while (it.hasNext()) {
            StationSession s = it.next();
            if (s.stopped.get()) {
                it.remove();
                continue;
            }
            try {
                // F2 part (a): keep s.puppetRef pointed at the performer's live ref every frame -
                // covers the NpcRole backend's one-tick deferred-spawn window (see
                // StationPuppetController#refreshPuppetRef). Runs upstream of the heartbeat AND the
                // step-frame drive below, so both see a fresh ref.
                StationPuppetController.refreshPuppetRef(s);
                // ... and, for a puppet authoring a Pitch/Roll tilt, apply it on the first frame
                // that has a ref to tilt (a no-op for every untilted session).
                StationPuppetController.applyPendingTilt(s, commandBuffer);
                // A beat's gesture clip (Puppet.ClipMs) has played out: back to the action's own loop
                // clip, so the double never stands frozen on a gesture's last frame between beats.
                if (StationStepDecisions.loopReturnDue(now, s.puppetLoopReturnAtMs)) {
                    s.puppetLoopReturnAtMs = 0L;
                    StationPuppetController.playStepClip(s, store, s.emoteId);
                }
                if (now >= s.nextHeartbeatAtMs) {
                    s.nextHeartbeatAtMs = now + HEARTBEAT_MS;
                    if (!heartbeat(s, world, store, commandBuffer)) {
                        it.remove();
                        continue;
                    }
                }
                if (s.programSuspended) {
                    // A step program (design 9.3) is mid-suspension - bypass the normal
                    // Work.CycleMs cadence gate entirely; resume once its own committed deadline
                    // passes (never re-derived here, matching the kernel's resume contract). The
                    // phase-1 implicit program has no Wait step, so this branch is unreached by
                    // the shipped sawmill; it exists for a future authored Wait-bearing program.
                    if (now >= s.stepDeadlineMs) {
                        int before = s.cyclesDone;
                        // Work.Overflow: what this pass cannot fit in the worker's bag tries their chests first.
                        boolean resumed = OverflowChests.during(s.overflowReach, workerGameMode(s, store),
                                () -> resumeCycleProgram(s, store, commandBuffer));
                        if (s.cyclesDone > before) {
                            // Only an authored Steps program ever suspends (the implicit program
                            // never does), so feedableCyclesAtStart is 0 here too: the completed
                            // pass reads full, its last beat done, same as the fresh-dispatch
                            // authored-program path.
                            notifySessionCycle(s, s.feedableCyclesAtStart);
                        }
                        if (!resumed) {
                            it.remove();
                            continue;
                        }
                    }
                } else if (now >= s.nextCycleAtMs) {
                    s.nextCycleAtMs = now + s.cycleMs;
                    if (!OverflowChests.during(s.overflowReach, workerGameMode(s, store),
                            () -> runCycle(s, store, commandBuffer))) {
                        it.remove();
                        continue;
                    }
                }
                if (s.swingIntervalMs > 0 && now >= s.nextSwingAtMs) {
                    s.nextSwingAtMs = now + s.swingIntervalMs;
                    runSwing(s, store, commandBuffer);
                }
            } catch (Throwable t) {
                Log.warn("STATION tick failed: " + t.getMessage(), t);
                stop(s, StopReason.PLAYER_EXIT, store, commandBuffer);
                it.remove();
            }
        }
    }

    /** Terminate checks in order + hold TTL refresh. Returns false when the session ended. */
    private boolean heartbeat(@Nonnull StationSession s, @Nonnull World world,
                              @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        if (s.ref == null || !s.ref.isValid() || s.ref.getStore() != store) {
            stop(s, StopReason.WORLD_CHANGED, null, null);
            return false;
        }
        // Block-gone by ITEM id, not by raw block-type id: this engine flips the primary block's
        // own interaction state mid-session (Custody.States Empty/Loaded/Working), and a state flip
        // REPLACES the block with its generated state variant, so a raw type-id compare would read
        // the engine's own flip as "the station is gone". See StationAnchors#blockGone.
        if (StationAnchors.blockGone(s.startBlockItemId, blockItemIdAt(world, s.blockX, s.blockY, s.blockZ),
                s.startBlockTypeId, blockTypeIdAt(world, s.blockX, s.blockY, s.blockZ))) {
            stop(s, StopReason.STATION_GONE, store, commandBuffer);
            return false;
        }
        // Required BLOCK sockets, re-verified beside the block-gone check (the engage-time
        // snapshot, so a mid-session catalog reload never half-changes the set): the pot broken
        // off the fire ends the session gracefully, the same stop family as a lost anchor.
        for (Custody.ResolvedSocket requiredSocket : s.requiredBlockSockets) {
            if (!blockSocketSatisfied(world, s.blockX, s.blockY, s.blockZ, requiredSocket)) {
                stop(s, StopReason.SOCKET_LOST, store, commandBuffer);
                return false;
            }
        }
        boolean mounted = s.seatMode || s.entityMountMode;
        if (seatModeShouldStop(mounted, StationMountController.isMounted(s.ref, store))) {
            stop(s, StopReason.MOVED, store, commandBuffer);
            return false;
        }
        // Walk-off (origin-delta) check: the Block route's native mount snaps the transform (no
        // check needed), and the Entity route only runs it when DismountOnMove is true (default -
        // the entity-mount controller has no native auto-dismount, so this IS the dismount; false
        // = hard-lock until crouch/re-press, the enchanting-circle look, design 9.2).
        if (!s.seatMode && (!s.entityMountMode || s.entityDismountOnMove)) {
            TransformComponent transform = store.getComponent(s.ref, TransformComponent.getComponentType());
            if (transform != null) {
                Vector3d pos = transform.getPosition();
                double dx = pos.x - s.originX;
                double dy = pos.y - s.originY;
                double dz = pos.z - s.originZ;
                if (dx * dx + dy * dy + dz * dz > s.maxMoveSq) {
                    stop(s, StopReason.MOVED, store, commandBuffer);
                    return false;
                }
            }
        }
        if (s.entityMountMode) {
            StationEntityMountController.snapBack(s.mountAnchorRef, store, s.blockX, s.blockY, s.blockZ);
        }
        MovementStatesComponent ms = store.getComponent(s.ref, MovementStatesComponent.getComponentType());
        if (ms != null && ms.getMovementStates() != null && ms.getMovementStates().crouching) {
            stop(s, StopReason.PLAYER_EXIT, store, commandBuffer);
            return false;
        }
        if (s.toolReq != null) {
            Player heartbeatPlayer = store.getComponent(s.ref, Player.getComponentType());
            boolean matches = heartbeatPlayer != null && heldToolMatches(heartbeatPlayer, s.toolReq);
            ItemStack heldStack = heartbeatPlayer != null
                    ? PlayerAccess.activeHotbarItem(heartbeatPlayer) : null;
            boolean broken = heldStack != null && heldStack.isBroken();
            StopReason toolStop = toolGateStopReason(matches, broken);
            if (toolStop != null) {
                if (toolStop == StopReason.TOOL_BROKEN) {
                    String heldItemId = heldStack != null && heldStack.getItemId() != null
                            ? heldStack.getItemId() : "";
                    StationEvents.fireToolBroke(store, s.playerRef, s.playerUuid, s.sessionId, s.stationId,
                            heldItemId);
                }
                stop(s, toolStop, store, commandBuffer);
                return false;
            }
        }
        if (System.currentTimeMillis() - s.startedAtMs >= s.maxDurationMs) {
            stop(s, StopReason.SESSION_CAP, store, commandBuffer);
            return false;
        }
        if (!stationsEnabled()) {
            stop(s, StopReason.FEATURE_DISABLED, store, commandBuffer);
            return false;
        }
        // Doneness while ENGAGED (throttled): the engaged session is itself a touch of its
        // primary block's stash, so a pot can burn under a player who keeps standing there (a
        // Duration hold longer than the window, an idle stretch). Guarded on the snapshot so a
        // window-less action never pays the claim resolve.
        if (s.doneness != null && s.doneness.hasReadyWindow()) {
            long nowMs = System.currentTimeMillis();
            if (nowMs >= s.nextDonenessSettleAtMs) {
                s.nextDonenessSettleAtMs = nowMs + DONENESS_SETTLE_MS;
                settleDoneness(world, custodyClaimAt(world, s.blockX, s.blockY, s.blockZ), s.doneness,
                        commandBuffer, s.playerRef, s.ref);
            }
        }
        StationHoldController.applyHold(s, store);
        return true;
    }

    /**
     * One cycle: an authored {@code Steps} program (design 9.3/9.5, phase 2 leg E - the anvil's
     * Enhance ritual) when the resolved action authors one; else a real Convert cycle when a
     * conversion is runnable, an opt-in idle practice cycle when materials are absent AND the
     * station enables {@code Work.Idle}, or a stop (out-of-inputs / inventory-full) otherwise.
     */
    private boolean runCycle(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
                             @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        StationAsset asset = StationCatalog.getInstance().getStation(s.stationId);
        if (asset == null) {
            stop(s, StopReason.STATION_GONE, store, commandBuffer);
            return false;
        }
        Player player = store.getComponent(s.ref, Player.getComponentType());
        if (player == null) {
            stop(s, StopReason.WORLD_CHANGED, null, commandBuffer);
            return false;
        }

        ActionResolver.ResolvedAction action = ActionResolver.resolve(asset, s.actionId);
        if (action.getSteps() != null && action.getSteps().length > 0) {
            int before = s.cyclesDone;
            boolean ran = runAuthoredProgram(s, store, commandBuffer, asset, action, player);
            if (s.cyclesDone > before) {
                // An authored Steps program has no resolved Convert conversion to read a pile
                // against: its fill counts beats instead (notifySessionBeat, from the dispatch),
                // and a completed pass reads full - feedableCyclesAtStart is 0 for this session
                // (see the engage-time snapshot), and a non-positive maximum draws a full bar.
                notifySessionCycle(s, s.feedableCyclesAtStart);
            }
            return ran;
        }

        Custody custody = action.getCustody();
        StationCustodyClaim claim = custody != null
                ? custodyClaimAt(sessionWorld(s), s.blockX, s.blockY, s.blockZ) : null;
        // The SAME conversion selection the engage check ran, re-resolved every cycle because
        // materials run out mid-session and the session's chosen output category still narrows the
        // recipe's derived conversions. A fallback with per-worker leaves (a preferred route, a share
        // ladder) is asked of the worker, off a lookup built only when it asks.
        FactorLookup worker = custody != null && fallbackAsksWorker(action.getRecipe())
                ? FactorRegistryImpl.getInstance().snapshotFor(
                        buildFactorContext(s, store, player, action, s.cyclesDone + 1))
                : null;
        ConversionCheck check = selectConversion(asset, action, player, claim, custody != null,
                s.chosenOutputCategory, null, worker);
        if (check.state == ConversionState.RUNNABLE) {
            if (s.idleMode) {
                s.idleMode = false;
                // Adversarial-verify F2 (decision 61a): materials arrived mid-session, the
                // classic loop is genuinely working again - relight the primary block
                // (idempotent; a no-Working station no-ops).
                enterWorkingState(s, null);
            }
            // Per-conversion pace precedence (seam wave decision 52): a RUNNABLE conversion that
            // authors its own DurationMs (or a baked FromCrafting.NativeTime transform) OVERRIDES
            // the heartbeat's Work.CycleMs advance for the NEXT cycle, and the action's Pace scales
            // whichever of the two runs; both are set in runRealCycle, against the cycle's snapshot.
            // A conversion with no override at an unpaced action leaves the cycleMs advance
            // untouched - byte-identical to before.
            int before = s.cyclesDone;
            boolean ran = runRealCycle(s, store, commandBuffer, asset, action, player, check);
            if (s.cyclesDone > before) {
                // Read AFTER the cycle committed its consume, so the pile this reports is what is
                // actually left - the SAME claim/inventory the cycle just drained, through the
                // SAME per-ingredient matcher firstRunnableConversion(FromCustody) resolved
                // availability with - counted in cycles at the worker's batch (the one this cycle ran), since a
                // batched cycle takes that many rows' worth of the pile.
                int feedable = custody != null
                        ? feedableCyclesFromCustody(check.inputs, claim, custody.effectiveSockets())
                        : feedableCyclesFromInventory(check.inputs, PlayerAccess.combinedBackpackStorageHotbar(player));
                notifySessionCycle(s, StationBatch.cyclesLeft(feedable, s.cycleBatch));
            }
            return ran;
        } else if (check.state == ConversionState.NO_INPUTS && s.idleEnabled) {
            if (!s.idleMode) {
                s.idleMode = true;
                toast(s.playerRef, RpgMsg.tr("ui.station.practice"));
                // Adversarial-verify F2 (decision 61a): idle practice converts nothing, so the
                // working look goes out (idempotent) - "off in every other state".
                exitWorkingState(s);
            }
            s.nextCycleAtMs = System.currentTimeMillis() + s.idleCycleMs;
            int before = s.cyclesDone;
            boolean ran = runIdleCycle(s, store, commandBuffer, action, player);
            if (s.cyclesDone > before) {
                // Idle practice converts nothing, so there is no pile to read either - same full
                // reading as the authored-program branch above.
                notifySessionCycle(s, s.feedableCyclesAtStart);
            }
            return ran;
        } else if (check.state == ConversionState.NO_INPUTS) {
            stop(s, StopReason.OUT_OF_INPUTS, store, commandBuffer);
            return false;
        } else { // NO_ROOM
            stop(s, StopReason.INVENTORY_FULL, store, commandBuffer);
            return false;
        }
    }

    /**
     * The real Convert cycle: design 9.3's "one engine, no dual path" - the pre-chosen {@code
     * check} conversion becomes the IMPLICIT four-step program ({@link ImplicitProgram}), walked
     * through {@link #dispatchProgram}, the SAME choke point an authored multi-action
     * {@code Steps} program uses. Precondition: {@code check.state == RUNNABLE}.
     *
     * <p>The implicit program has no {@code Wait} step, so it NEVER suspends - this call always
     * resolves synchronously to {@code Completed} or {@code Failed} within the SAME frame (the
     * byte-stable regression anchor: today's sawmill schedules exactly as before, every
     * pre-refactor behavior test stays green).
     */
    private boolean runRealCycle(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
                                 @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull StationAsset asset,
                                 @Nonnull ActionResolver.ResolvedAction action, @Nonnull Player player,
                                 @Nonnull ConversionCheck check) {
        int attemptCycleIndex = s.cyclesDone + 1;
        long cycleStartMs = System.currentTimeMillis();
        // The piece this cycle is about, captured BEFORE the snapshot so the item factors read it:
        // the addressed pile's unique stack or its oldest matching material for a custody action,
        // the exact-item input for the inventory route.
        Custody custody = action.getCustody();
        s.factorItem = custody != null
                ? pieceInCustody(custodyClaimAt(sessionWorld(s), s.blockX, s.blockY, s.blockZ),
                        custody.effectiveSockets(), null, check.inputs)
                : pieceFromInventoryInput(check.inputs);
        // ONE FactorSnapshot serves the whole cycle (the Convert phase's yield read, the Bonus rolls
        // and any Stamp phase), so two ladders reading the same factor can never disagree.
        FactorLookup snapshot = FactorRegistryImpl.getInstance().snapshotFor(
                buildFactorContext(s, store, player, action, attemptCycleIndex));
        // The classic loop's own interval: the conversion's DurationMs when it authors one, else Work.CycleMs,
        // scaled by the action's composed Pace for this worker (the action's ladder and every extension's, the
        // action's clamp, every stretch). Read here, per cycle, off this cycle's snapshot.
        StationPacing.Composed pace = effectivePace(asset, action);
        double paceScale = pace.isNeutral() ? StationPacing.NEUTRAL : StationPacing.multiplier(pace, snapshot::resolve);
        if (check.durationMs > 0 || paceScale != StationPacing.NEUTRAL) {
            long baseMs = check.durationMs > 0 ? check.durationMs : s.cycleMs;
            s.nextCycleAtMs = cycleStartMs + Math.max(1L, StationPacing.scaleMs(baseMs, paceScale));
        }
        // The chosen conversion rides the dispatch as the Convert phase's PRESELECTED row, so the
        // implicit program converts through the very code path an authored Convert beat runs -
        // yield, the yield breakdown, the cycle output, the consume, the produce and the input hook
        // all live in that one phase. The action's effective Bonus rides the program's own Roll
        // phase, which is why this route runs no separate completion-time pass.
        List<StationStep> steps = ImplicitProgram.build(effectiveBonus(asset, action), action.getPresentation());
        return dispatchProgram(s, store, commandBuffer, asset, action, player, steps,
                attemptCycleIndex, 0, false, snapshot, false, check);
    }

    /**
     * An AUTHORED {@code Steps} program cycle attempt (design 9.3/9.5, phase 2 leg E): unlike
     * {@link #runRealCycle}, there is no live {@code ConversionCheck} - the program's own steps
     * (Consume/Produce/Roll/Stamp/...) validate and mutate whatever they individually need
     * (custody, inventory, reagents).
     */
    private boolean runAuthoredProgram(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, @Nonnull Player player) {
        List<StationStep> steps = effectiveProgramSteps(asset, action);
        int attemptCycleIndex = s.cyclesDone + 1;
        // An authored program has no single "cycle output" until a Convert beat runs one; an
        // OutputItems grant before that has nothing to add to and is dropped
        // (LOOT_OUTPUT_ITEMS_NO_CYCLE_OUTPUT flags a program with no Convert at all).
        s.cycleOutputItemId = null;
        // The piece this pass works, captured BEFORE the snapshot: under Work.Queue the NEXT filled
        // socket in authored order takes this pass (its id addresses the Convert phase's drain and
        // its piece is what the item factors read); otherwise the first Item socket's piece.
        Custody custody = action.getCustody();
        StationCustodyClaim claim = custody != null ? custodyClaimAt(sessionWorld(s), s.blockX, s.blockY, s.blockZ) : null;
        List<Custody.ResolvedSocket> sockets = custody != null ? custody.effectiveSockets() : List.of();
        s.queueSocketId = queueSocketFor(claim, action, sockets);
        s.factorItem = pieceInCustody(claim, sockets, s.queueSocketId, null);
        return dispatchProgram(s, store, commandBuffer, asset, action, player, steps, attemptCycleIndex, 0, false);
    }

    /**
     * The program an action ACTUALLY runs: its own authored {@code Steps}, plus any insertions an
     * {@code Action}-targeted {@code ExtensionAsset} contributes, in apply order. Empty for an
     * action that authors no program at all.
     *
     * <p>The merge lives HERE, at the read, rather than on {@code ResolvedAction.getSteps()} - see
     * that accessor's javadoc for why. The rule this placement buys: an insertion can only ADD
     * beats to a program the action already authors, never conjure one, so which engine an action
     * runs (authored program versus the recipe-driven convert loop) stays entirely base-owned.
     * Every read of "the program this session will run" routes through here so the engage-time
     * derivations (walk-anchor reachability, whether the program drives its own puppet clips) and
     * the dispatch itself can never disagree about which steps exist.
     */
    @Nonnull
    static List<StationStep> effectiveProgramSteps(@Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action) {
        StationStep[] authored = action.getSteps();
        if (authored == null || authored.length == 0) {
            return List.of();
        }
        List<StationStep> base = Arrays.asList(authored);
        String target = ActionResolver.actionTargetId(asset, action.getActionId());
        if (target == null) {
            return base;
        }
        // Insertions first, then the per-beat overlays, so an overlay reaches an inserted beat by its Id too.
        ExtensionCatalog extensions = ExtensionCatalog.getInstance();
        return extensions.applyToActionStepOverlays(asset.getId(), target,
                extensions.applyToActionSteps(asset.getId(), target, base));
    }

    /**
     * The action's EFFECTIVE {@code Bonus}: its own group, plus every matching
     * {@code ExtensionAsset}'s appended lootables and inline rolls. The ONE read all THREE Bonus
     * routes share - the implicit convert cycle (which hands it to its program's own Roll phase),
     * an authored program's completed pass, and the session's Completion pass - so no route can
     * ever see a different effective Bonus than another for the same action.
     *
     * <p>What each referenced table HOLDS is resolved one step later, by
     * {@link StationLootEngine#resolve}, so every route reads a shared table the same way: its
     * extension-composed rolls and its pool alike. Trigger filtering is deliberately not done at
     * either step - {@link StationLootEngine#rollAndGrant} takes the trigger and skips every roll
     * that does not carry it, so one read serves the {@code Cycle} and {@code Completion} passes.
     */
    @Nullable
    static LootRef effectiveBonus(@Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action) {
        LootRef bonus = action.getBonus();
        String target = ActionResolver.actionTargetId(asset, action.getActionId());
        if (target != null) {
            bonus = ExtensionCatalog.getInstance().applyToActionBonus(asset.getId(), target, bonus);
        }
        return bonus;
    }

    /**
     * Re-enters a {@code programSuspended} session's in-flight program at
     * {@code s.programIndex}, called from {@link #tickFrameOnce} once {@code s.stepDeadlineMs}
     * passes - bypassing the normal {@code Work.CycleMs} cadence gate entirely while suspended.
     * Rebuilds NOTHING from live inventory state (the whole point of {@link StationSession}'s
     * {@code activeProgram*} snapshot fields, design 9.3: a resume must never re-derive WHICH
     * conversion is running, since the live inventory may have changed mid-suspension).
     */
    private boolean resumeCycleProgram(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
                                       @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        StationAsset asset = StationCatalog.getInstance().getStation(s.stationId);
        if (asset == null) {
            stop(s, StopReason.STATION_GONE, store, commandBuffer);
            return false;
        }
        Player player = store.getComponent(s.ref, Player.getComponentType());
        if (player == null) {
            stop(s, StopReason.WORLD_CHANGED, null, commandBuffer);
            return false;
        }
        List<StationStep> steps = s.activeProgramSteps;
        if (steps == null) {
            Log.warn("STATION resume with no active program snapshot for '" + s.stationId + "' - stopping");
            stop(s, StopReason.STEP_FAILED, store, commandBuffer);
            return false;
        }
        ActionResolver.ResolvedAction action = ActionResolver.resolve(asset, s.actionId);
        return dispatchProgram(s, store, commandBuffer, asset, action, player, steps,
                s.activeProgramCycleIndex, s.programIndex, true);
    }

    /**
     * The ONE {@link StationStepKernel} dispatch choke point (fresh start AND resume both funnel
     * here): builds the per-run {@link StationStepContext}, walks {@code steps} from
     * {@code startIndex}, and applies the THREE possible outcomes. {@code s.cyclesDone}
     * increments ONLY on {@code Completed} (never on a mid-program failure - the pre-refactor
     * "only count a real success" invariant); {@code attemptCycleIndex} (the value a Roll/Command
     * step's placeholder + factor-context substitution sees, and the value the cycle-completed
     * event fires with below) is {@code s.cyclesDone + 1}, computed ONCE by the caller before the
     * walk starts so it stays stable across a suspend/resume pair without persisting the counter
     * early.
     *
     * <p>{@code Work.Looping: false} (design 9.3's "one completed program run completes the
     * SESSION" - the anvil's Enhance ritual): a COMPLETED program under a non-repeating action
     * stops the session right here, non-silent, immediately after the cycle-completed event fires
     * (so every listener still sees the last cycle) - never schedules another cycle attempt.
     *
     * <p><b>The {@code resuming} flag + the stepDeadlineMs hardening (round-7):</b> {@code false}
     * from {@link #runRealCycle}/{@link #runAuthoredProgram} (a FRESH cycle attempt,
     * {@code startIndex} always 0), {@code true} from {@link #resumeCycleProgram} (re-entering a
     * previously suspended program at {@code s.programIndex}, which can itself legally be 0 - so
     * {@code startIndex == 0} alone can NEVER distinguish a fresh dispatch from a resume, this
     * explicit flag is the only reliable signal). A FRESH dispatch EXPLICITLY resets
     * {@code s.stepDeadlineMs} to 0 before the walk starts - this used to be an IMPLICIT invariant
     * only (every {@code Wait} step resets its own committed deadline to 0 the instant it succeeds,
     * so a fresh dispatch "should" already read 0 by construction), made explicit so a fresh
     * program's very first {@code Wait} step can never inherit a stale nonzero value from anywhere.
     * Also feeds {@link StationStepContext#resumingStep} (the step object at {@code startIndex}
     * when {@code resuming} is true, else {@code null}) - {@code StationStepRegistry}'s generic
     * per-step Presentation entry AND the round-8 per-step puppet clip read it to skip the
     * suspend-resume RE-CHECK of an already-played step.
     */
    private boolean dispatchProgram(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, @Nonnull Player player, @Nonnull List<StationStep> steps,
            int attemptCycleIndex, int startIndex, boolean resuming) {
        // The AUTHORED-program entry (a fresh pass and a resume alike): such a program carries no
        // implicit Roll phase for the action's own Bonus, so its Cycle-trigger pass runs at
        // completion instead - see rollCycleBonus - unless one of its beats authors RollBonus and
        // rolls it there (StationStepDecisions#programRollsBonusAtBeat).
        boolean ran = dispatchProgram(s, store, commandBuffer, asset, action, player, steps,
                attemptCycleIndex, startIndex, resuming, null,
                !StationStepDecisions.programRollsBonusAtBeat(steps), null);
        // The session row fills beat by beat: a pass now holding on a beat reports the beats behind
        // it, once per beat - on a fresh pass (so a queued piece starts the bar over) and on a
        // resume that moved on, never on a walk or a hold re-entering the same beat each frame.
        // A completed pass reads full through notifySessionCycle in the caller.
        if (ran && s.programSuspended && (!resuming || s.programIndex != startIndex)) {
            notifySessionBeat(s, s.programIndex, steps.size());
        }
        return ran;
    }

    /**
     * As above, with an optional PRE-BUILT {@code presetSnapshot} the caller already resolved
     * factors against. {@link #runRealCycle} passes its own so the {@code Recipe.Yield} transform and
     * this cycle's loot rolls read the IDENTICAL resolved factor numbers - the "one aggregation, two
     * consumers" invariant {@code FactorSnapshot} exists for, which a second snapshot per cycle would
     * quietly break (a factor is free to vary between two resolutions within one cycle).
     *
     * <p>{@code bonusAtCompletion} says WHERE this dispatch's action-level {@code Bonus} pass
     * happens, which is the ONE thing the two program shapes genuinely differ on: the implicit
     * convert program embeds the action's rolls as its own Roll phase and passes {@code false} (a
     * second pass here would double every cycle's loot), while an authored program has no such
     * phase and passes {@code true} so its completed pass still resolves the SAME
     * {@code Cycle}-trigger moment. Either way the moment is "this action completed a cycle", fired
     * exactly once per completed pass.
     */
    private boolean dispatchProgram(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, @Nonnull Player player, @Nonnull List<StationStep> steps,
            int attemptCycleIndex, int startIndex, boolean resuming,
            @Nullable FactorLookup presetSnapshot, boolean bonusAtCompletion,
            @Nullable ConversionCheck preselected) {
        if (!resuming) {
            // A FRESH cycle attempt explicitly zeroes the suspend deadline AND the per-step
            // iteration counter before the walk starts, so a fresh program's very first Duration
            // hold / Repeat step can never inherit a stale nonzero value (an explicit guarantee on
            // top of every step's own success-path reset).
            s.stepDeadlineMs = 0L;
            s.stepIteration = 0;
        }
        FactorLookup snapshot = presetSnapshot != null ? presetSnapshot
                : FactorRegistryImpl.getInstance().snapshotFor(
                        buildFactorContext(s, store, player, action, attemptCycleIndex));
        StationStepContext ctx = new StationStepContext(s, store, commandBuffer, player, asset, action, snapshot,
                steps, attemptCycleIndex, effectivePace(asset, action), preselected);

        CastKernel.Walk<StationStepResult> walk = StationStepKernel.runResumable(ctx, startIndex);
        if (walk instanceof CastKernel.Walk.Suspended<StationStepResult> suspended) {
            s.programSuspended = true;
            s.programIndex = suspended.resumeIndex();
            s.activeProgramSteps = steps;
            s.activeProgramCycleIndex = attemptCycleIndex;
            return true;
        }
        s.programSuspended = false;
        s.programIndex = 0;
        s.activeProgramSteps = null;
        if (walk instanceof CastKernel.Walk.Failed<StationStepResult> failed) {
            StationStepResult.Fail fail = (StationStepResult.Fail) failed.result();
            Log.warn("STATION step program failed for '" + s.stationId + "' at step index "
                    + failed.atIndex() + ": " + fail.message());
            stop(s, fail.reason(), store, commandBuffer);
            return false;
        }

        s.cyclesDone++;
        // Iteration refund ledger: a COMPLETED program cycle committed every output (to inventory
        // or custody), so nothing is owed - the pass COMMITS: every refund half clears, so a stop
        // between cycles refunds nothing, and any consume no produce committed yet (a Consume beat
        // with nothing produced after it) reaches the input-consumed hook now, once. A mid-cycle
        // stop still refunds whatever was recorded before the commit, and reports none of it.
        commitIteration(s, store);
        // The worker's wear ladder, re-read off THIS pass's snapshot, scales the cycle drain (and the swings that
        // follow it); a fraction pays its whole part and the rest as the chance of one point more.
        if (s.wearLadder != null) {
            s.wearScale = ContributionScaling.multiplier(s.wearLadder, snapshot::resolve);
        }
        if (s.durabilityPerCycle > 0) {
            drainHeldToolDurability(store, s.ref, player, wearAmount(s.durabilityPerCycle, s.wearScale));
        }
        // An authored program's Cycle-trigger Bonus pass, against the snapshot THIS dispatch pass
        // ran on. On a fresh single-pass program that IS the snapshot the whole walk used; on a
        // RESUMED one it is a fresh snapshot this pass built (the 8-arg overload passes no preset),
        // so a factor that moves while the program is suspended reads differently here than it did
        // for the legs before the hold - accepted, not papered over. BEFORE the cycle-completed
        // event, so a granted Roll.Grants.Contributions rides THIS cycle's event exactly as it does
        // on the implicit route (where the Roll phase ran inside the walk that just finished).
        if (bonusAtCompletion) {
            rollCycleBonus(s, store, commandBuffer, asset, action, player, snapshot, attemptCycleIndex);
        }
        // The action's ContributionScale ladder, resolved against the SAME snapshot this dispatch
        // pass already built - one factor aggregation, every consumer.
        double scale = ContributionScaling.multiplier(action.getContributionScale(), snapshot::resolve);
        onCycleCompleted(s, store, commandBuffer, action, false, s.cyclesDone, scale);

        StationAsset.Work work = action.getWork();
        // The worker hears the cycle (and, at a queue, how many pieces still wait) through the shared WorkNotice.
        StationNotices.cycleDone(s, store, commandBuffer,
                work != null && work.effectiveQueue() ? queueLeft(s, action) : 0);
        // The ritual queue (Work.Queue): while another filled socket waits, the next pass takes it
        // on the next frame (one full ritual after another), whatever Looping says; once every
        // socket is empty the ordinary end-of-pass rule below decides.
        if (work != null && work.effectiveQueue() && queueHasNext(s, action)) {
            s.nextCycleAtMs = System.currentTimeMillis();
            return true;
        }
        if (work != null && !work.effectiveLooping()) {
            stop(s, StopReason.RITUAL_COMPLETE, store, commandBuffer);
            return false;
        }
        return true;
    }

    /**
     * Each worker's last session count per station and action ({@code Work.Carry}): the count it reached and when it
     * ended, keyed {@code <player>:<station>:<action>} lower-cased. Transient and single-process by design: a carry
     * window is seconds to minutes, so it survives a relog on the same server and nothing older is worth saving; an
     * entry is taken when the worker's next session there reads it.
     */
    private final ConcurrentHashMap<String, CarriedCount> lastCounts = new ConcurrentHashMap<>();

    /** Where a session's count stood when it ended. */
    private record CarriedCount(int cycles, long endedAtMs) {
    }

    @Nonnull
    private static String carryKey(@Nonnull UUID player, @Nullable String stationId, @Nullable String actionId) {
        return (player + ":" + stationId + ":" + actionId).toLowerCase(Locale.ROOT);
    }

    /** The worker's game mode for the overflow chests' permission check; null when it cannot be read (no chest). */
    @Nullable
    private static GameMode workerGameMode(@Nonnull StationSession s, @Nonnull Store<EntityStore> store) {
        if (s.overflowReach <= 0 || s.ref == null || !s.ref.isValid()) {
            return null;
        }
        try {
            Player player = store.getComponent(s.ref, Player.getComponentType());
            return player != null ? player.getGameMode() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Note where {@code s}'s count stood as it stopped, when it counted anything. */
    private void rememberCount(@Nonnull StationSession s) {
        int count = s.cyclesDone + s.carriedCycles;
        if (count > 0 && s.playerUuid != null) {
            lastCounts.put(carryKey(s.playerUuid, s.stationId, s.actionId),
                    new CarriedCount(count, System.currentTimeMillis()));
        }
    }

    /**
     * The count {@code s} carries in under {@code work}'s {@code Carry}: the worker's last session here, when it ended
     * no more than {@code Within} seconds ago (read for the worker now); 0 otherwise. Taking the note either way, so a
     * count carries once.
     */
    private int carriedCycles(@Nonnull StationSession s, @Nullable StationAsset.Work work,
            @Nullable Store<EntityStore> store, @Nonnull Player player,
            @Nonnull ActionResolver.ResolvedAction action) {
        if (s.playerUuid == null) {
            return 0;
        }
        CarriedCount last = lastCounts.remove(carryKey(s.playerUuid, s.stationId, action.getActionId()));
        StationAsset.Work.Carry carry = work != null ? work.getCarry() : null;
        if (last == null || carry == null || carry.getWithin() == null) {
            return 0;
        }
        int withinSeconds = countOf(carry.getWithin(),
                FactorRegistryImpl.getInstance().snapshotFor(buildFactorContext(s, store, player, action, 1)));
        return StationCarry.carries(last.cycles(), last.endedAtMs(), System.currentTimeMillis(), withinSeconds)
                ? last.cycles() : 0;
    }

    /** How many filled Item sockets the ritual queue still holds after this pass (the queue's pieces waiting). */
    private int queueLeft(@Nonnull StationSession s, @Nonnull ActionResolver.ResolvedAction action) {
        Custody custody = action.getCustody();
        StationCustodyClaim claim = custody == null ? null
                : custodyClaimAt(sessionWorld(s), s.blockX, s.blockY, s.blockZ);
        if (claim == null) {
            return 0;
        }
        Predicate<String> workable = queueWorkable(claim);
        int left = 0;
        for (Custody.ResolvedSocket socket : custody.effectiveSockets()) {
            if (socket.itemRoute() && workable.test(socket.id())) {
                left++;
            }
        }
        return left;
    }

    /** Does another filled Item socket wait for the ritual queue after this pass? */
    private boolean queueHasNext(@Nonnull StationSession s, @Nonnull ActionResolver.ResolvedAction action) {
        Custody custody = action.getCustody();
        if (custody == null) {
            return false;
        }
        StationCustodyClaim claim = custodyClaimAt(sessionWorld(s), s.blockX, s.blockY, s.blockZ);
        return claim != null && StationCustody.nextFilledSocket(custody.effectiveSockets(),
                queueWorkable(claim)) != null;
    }

    /**
     * Under {@code Work.Queue} the NEXT filled socket in authored order, the one the next pass works; null for an
     * action with no queue or no claim.
     */
    @Nullable
    private static String queueSocketFor(@Nullable StationCustodyClaim claim, @Nonnull ActionResolver.ResolvedAction action,
            @Nonnull List<Custody.ResolvedSocket> sockets) {
        boolean queue = action.getWork() != null && action.getWork().effectiveQueue();
        return queue && claim != null ? StationCustody.nextFilledSocket(sockets, queueWorkable(claim)) : null;
    }

    /**
     * The piece the NEXT pass of {@code action} works at a claim: the queue's next filled socket under
     * {@code Work.Queue}, else the first Item socket, the same capture a session takes as a pass begins; null when
     * nothing stands there.
     */
    @Nullable
    static ItemStack nextPiece(@Nullable StationCustodyClaim claim, @Nonnull ActionResolver.ResolvedAction action) {
        Custody custody = action.getCustody();
        if (custody == null || claim == null) {
            return null;
        }
        List<Custody.ResolvedSocket> sockets = custody.effectiveSockets();
        return pieceInCustody(claim, sockets, queueSocketFor(claim, action, sockets), null);
    }

    /**
     * The ritual queue's filled test over a live claim: a socket that still counts something and
     * holds no piece the metadata guard refuses ({@link StationMetadataGuard#workable}), so the
     * queue works past a guarded piece rather than stopping on it.
     */
    @Nonnull
    private static Predicate<String> queueWorkable(@Nonnull StationCustodyClaim claim) {
        return StationMetadataGuard.workable(id -> claim.totalQuantity(id) > 0,
                StationMetadataGuard.refusedPieces(claim));
    }

    /**
     * The action's {@code Cycle}-trigger Bonus pass fired from a step marked {@code RollBonus}
     * (the beat-level knob): the SAME effective Bonus, the same snapshot and the same grant handoff
     * the completion-time pass uses, just earlier.
     */
    static void rollBonusAtBeat(@Nonnull StationStepContext ctx) {
        rollCycleBonus(ctx.session, ctx.store, ctx.commandBuffer, ctx.asset, ctx.action, ctx.player,
                ctx.snapshot, ctx.cycleIndex);
    }

    // ==================== The ONE input-consumed hook and the commits that reach it ====================
    //
    // Every path on which a station consumes input reaches onInputConsumed exactly once, AFTER that
    // consumption commits, and a consumption that is refunded never reaches it:
    //   - a session consume (a Consume phase, or a Convert phase's own drain) records its batch into
    //     the iteration ledger's hook half (recordIterationConsumedInputs) beside the refund halves;
    //     the commit (commitIteration: a committed produce, a committed conversion, a completed
    //     program pass) reports it, and a refund at stop drops it;
    //   - a Stamp phase's reagents commit with the enhanced stack (reportCommittedConsumption);
    //   - an unattended settle commits its transform to the stash and reports it with no worker
    //     (settleUnattendedAt).

    /**
     * THE ONE input-consumed hook, session-free so every path can reach it: called exactly once
     * per committed consumption, after the commit, with the REAL stacks that were consumed (the
     * metadata-bearing piece when a single-item socket gave it up, else bare stacks of the drained
     * ids), each with the custody socket it came out of ({@link ConsumedInput#socketId()}, null for
     * the inventory route), plus the worker (null on an unattended settle), the world and block,
     * and the station and action ids ({@link InputConsumption}). It fires the api's
     * {@code StationInputConsumedEvent} ({@link StationEvents#fireInputConsumed}); the
     * {@code STATION_INPUT} objective kind rides that event through
     * {@code progression.StationProgressProducers}, which credits the worker and nobody on an
     * unattended settle. Never throws.
     *
     * <p>One drop remains, by design: an attended consumption whose session has lost its worker
     * handle, entity ref or uuid, or whose world can no longer be resolved off the worker's entity,
     * is not reported at all (teardown racing the phase; see {@link #attendedConsumption}), rather
     * than reported with a partial worker that would read as an unattended settle.
     */
    static void onInputConsumed(@Nonnull Store<EntityStore> store, @Nonnull InputConsumption consumption) {
        if (consumption.consumed().isEmpty()) {
            return;
        }
        Log.fine("STATION input consumed at '" + consumption.stationId() + "' (" + consumption.consumed().size()
                + " stack(s), " + (consumption.hasWorker() ? "attended" : "unattended") + ")");
        StationEvents.fireInputConsumed(store, consumption.playerRef(), consumption.worker(), consumption.workerId(),
                consumption.worldUuid(), consumption.blockX(), consumption.blockY(), consumption.blockZ(),
                consumption.stationId(), consumption.actionId(), consumption.consumed());
    }

    /**
     * The session's consumption record for a batch taken at {@code anchorId} (null or {@code Self}
     * for the station's own block): the worker, the world, the block that pile stood at and the
     * session's station and action. The world is the STATION's own, read off the worker's entity
     * ({@link #sessionWorld}): the consumption happened at this station, whatever handle the
     * worker carries (a {@code PlayerRef} names no world only before its first join, never
     * between worlds, so it was never the right authority here). An attended record always names
     * its WHOLE worker (handle, entity ref and uuid, what {@link InputConsumption#hasWorker}
     * reads), so it never reads as unattended. Null when nothing was consumed, or the session has
     * lost part of its worker or its entity is gone (teardown racing the phase), in which case
     * nothing is reported.
     */
    @Nullable
    static InputConsumption attendedConsumption(@Nonnull StationSession s, @Nullable String anchorId,
            @Nonnull List<ConsumedInput> consumed) {
        try {
            if (consumed.isEmpty() || s.playerRef == null || s.ref == null || s.playerUuid == null
                    || s.stationId == null || s.actionId == null) {
                return null;
            }
            World world = sessionWorld(s);
            UUID worldUuid = world != null ? worldUuidOf(world) : null;
            if (worldUuid == null) {
                Log.fine("STATION input consumption at '" + s.stationId + "' names no world, not reported");
                return null;
            }
            String blockKey = anchorBlockKeyFor(s, anchorId);
            int[] coords = blockKey != null ? anchorCoords(s, anchorId, blockKey) : null;
            int x = coords != null ? coords[0] : s.blockX;
            int y = coords != null ? coords[1] : s.blockY;
            int z = coords != null ? coords[2] : s.blockZ;
            return new InputConsumption(s.playerRef, s.ref, s.playerUuid, worldUuid, x, y, z,
                    s.stationId, s.actionId, List.copyOf(consumed));
        } catch (Throwable t) {
            Log.fine("STATION input consumption unreadable for '" + s.stationId + "': " + t.getMessage());
            return null;
        }
    }

    /**
     * Records a session consume's batch into the HOOK half of the iteration ledger
     * ({@link StationSession#iterationConsumedInputs}), beside the refund halves the same body
     * already wrote: the consumption is not final yet, so it waits for {@link #commitIteration}
     * (reported once) or a refund at stop (dropped unreported).
     */
    static void recordIterationConsumedInputs(@Nonnull StationSession s, @Nullable String anchorId,
            @Nonnull List<ConsumedInput> consumed) {
        InputConsumption consumption = attendedConsumption(s, anchorId, consumed);
        if (consumption != null) {
            s.iterationConsumedInputs.add(consumption);
        }
    }

    /**
     * A consumption that is final the moment it lands, outside the iteration ledger: a
     * {@code Stamp} phase's reagents, which commit with the enhanced stack and are never refunded
     * by a later stop (the phase restores them itself on its own failure, before this is reached).
     * Reported straight to the hook.
     */
    static void reportCommittedConsumption(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nullable String anchorId, @Nonnull List<ConsumedInput> consumed) {
        InputConsumption consumption = attendedConsumption(s, anchorId, consumed);
        if (consumption != null) {
            onInputConsumed(store, consumption);
        }
    }

    /**
     * THE iteration COMMIT, the one call every commit point makes (a committed {@code Produce}, a
     * committed {@code Convert}, a completed program pass): the iteration's consumption is final,
     * so the ledger commits ({@link #commitIterationLedger}: every refund half clears, the hook
     * half is taken) and THEN each taken consumption reaches the hook, once. That order is the
     * contract: a stop after this point refunds nothing, and a stop before it refunds everything
     * and reports nothing.
     */
    static void commitIteration(@Nonnull StationSession s, @Nonnull Store<EntityStore> store) {
        List<ConsumedInput> committed = new ArrayList<>();
        for (InputConsumption consumption : commitIterationLedger(s)) {
            onInputConsumed(store, consumption);
            committed.addAll(consumption.consumed());
        }
        if (!committed.isEmpty()) {
            s.lastCommittedInputs = committed;
        }
    }

    /**
     * An {@code rpgstations:input_refund} the cycle's pass collected: {@code share} of the session's last committed
     * input goes back to the worker (hotbar, storage, then the ground at the station), each stack's share resolved
     * once (the whole part always, the fraction as the chance of one more), and the input is then spent, so the same
     * commit is never refunded twice. Only what is committed is refunded (a stop before the commit gives the whole
     * input back already), and never a single-item socket's own piece (a stack of one that the item cannot stack:
     * the gear a table unmakes), only stackable input. Nothing with no share, no worker or nothing committed.
     */
    private static void refundInputs(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nullable CommandBuffer<EntityStore> commandBuffer, @Nullable Player player, double share) {
        List<ConsumedInput> committed = s.lastCommittedInputs;
        if (!(share > 0.0) || player == null || committed == null || committed.isEmpty()) {
            return;
        }
        s.lastCommittedInputs = null;
        for (ConsumedInput input : committed) {
            ItemStack stack = input.stack();
            if (stack == null || stack.isEmpty() || stack.getItem() == null || stack.getItem().getMaxStack() <= 1) {
                continue;
            }
            int back = StochasticCount.resolve(stack.getQuantity() * Math.min(1.0, share),
                    () -> ThreadLocalRandom.current().nextDouble());
            if (back <= 0) {
                continue;
            }
            boolean landed = ItemGrantUtil.grantOrDrop(player, new ItemStack(stack.getItemId(), back),
                    commandBuffer, store, s.blockX, s.blockY, s.blockZ);
            if (landed && s.playerRef != null) {
                notifyItemGain(s, stack.getItemId());
            }
        }
    }

    /**
     * PURE, the ledger half of {@link #commitIteration}: the refund halves clear
     * ({@link #clearIterationLedgerOnCommittedProduce}) and the hook half is TAKEN, answered for
     * the caller to report and cleared, so no later commit reports the same consumption again.
     */
    @Nonnull
    static List<InputConsumption> commitIterationLedger(@Nonnull StationSession s) {
        List<InputConsumption> committed = s.iterationConsumedInputs.isEmpty()
                ? List.of() : List.copyOf(s.iterationConsumedInputs);
        s.iterationConsumedInputs.clear();
        clearIterationLedgerOnCommittedProduce(s);
        return committed;
    }

    /**
     * A single-item socket gave up its piece to a custody consume: the prop that rendered
     * THAT stack goes with it in the same tick, so nothing stands on the surface for a piece that
     * no longer exists. A count pile keeps its prop while its record stands (the classic look).
     */
    void onUniqueConsumed(@Nonnull StationSession s, @Nullable String anchorId, @Nonnull String socketId,
            @Nullable CommandBuffer<EntityStore> commandBuffer) {
        String blockKey = anchorBlockKeyFor(s, anchorId);
        if (blockKey != null) {
            despawnDisplay(blockKey, socketId, commandBuffer);
        }
    }

    /**
     * Records ONE real cycle's DETERMINISTIC yield per produced item, for the summary panel's
     * per-produced-row breakdown line ({@link StationSession.YieldBreakdown}). The bonus half of that
     * line is filled in separately, by whatever {@code Roll.Grants.OutputItems} the cycle's Bonus
     * rolls hand over ({@link StationSession.YieldBreakdown#addBonus}).
     *
     * <p>It records {@code changed = false} for a cycle whose yield did not move the number - a
     * starter tool producing exactly the conversion's own quantity leaves the breakdown line
     * hidden. A recipe with NO {@code Yield} group is still recorded (every cycle contributing
     * {@code changed = false}), because {@code Yield} is not the only thing that can move the
     * number: a Bonus roll's {@code Grants.OutputItems} adds bonus items to a recipe that authors
     * no {@code Yield} at all, and skipping the record here left {@link StationSession.YieldBreakdown
     * #addBonus} with no entry to fill - so exactly the case the breakdown line exists to explain
     * ("your tool is earning you extra") was the one case it never rendered.
     */
    static void recordYieldBreakdown(@Nonnull StationSession s, @Nullable Ingredient[] authored,
            @Nonnull Ingredient[] produced) {
        if (authored == null) {
            return;
        }
        for (int i = 0; i < produced.length && i < authored.length; i++) {
            Ingredient out = produced[i];
            Ingredient src = authored[i];
            if (out == null || src == null || out.getItemId() == null || out.getItemId().isBlank()) {
                continue;
            }
            int quantity = out.effectiveQuantity();
            s.producedYield.computeIfAbsent(out.getItemId(), k -> new StationSession.YieldBreakdown())
                    .add(quantity, quantity != src.effectiveQuantity());
        }
    }

    /**
     * A normalized {@code (itemId, consumedAmount)} read of one live
     * {@code ResourceSlotTransaction}'s pre-removal stack, for the PURE
     * {@link #tallyConsumedResource} core.
     */
    static final class ConsumedSlot {
        @Nullable final String itemId;
        final int consumed;

        ConsumedSlot(@Nullable String itemId, int consumed) {
            this.itemId = itemId;
            this.consumed = consumed;
        }
    }

    /**
     * PURE core: fold {@code consumedSlots} into {@code tally} (summing per item id), falling
     * back to tallying the raw {@code resourceTypeId} itself only when no slot yielded a
     * usable item id.
     */
    static void tallyConsumedResource(@Nonnull Map<String, Integer> tally, @Nonnull List<ConsumedSlot> consumedSlots,
                                      @Nonnull String resourceTypeId) {
        if (!mergeConsumedSlots(tally, consumedSlots)) {
            tally.merge(resourceTypeId, 1, Integer::sum);
        }
    }

    /**
     * PURE: merge each usable {@code (itemId, consumed)} slot into {@code tally} (summing per item
     * id); returns {@code true} when at least one slot merged. The shared fold every consume-ledger
     * path routes through - the {@code ResourceTypeId} family route ({@link #tallyConsumedResource},
     * which adds the raw-type fallback on an empty result) AND the Stamp reagent route
     * ({@link #tallyConsumedStacks}, whose reagents always carry concrete drained ids, so it needs
     * no fallback). ONE consumed-ledger authority, no parallel bookkeeping.
     */
    static boolean mergeConsumedSlots(@Nonnull Map<String, Integer> tally, @Nonnull List<ConsumedSlot> consumedSlots) {
        boolean any = false;
        for (ConsumedSlot slot : consumedSlots) {
            if (slot == null || slot.itemId == null || slot.consumed <= 0) {
                continue;
            }
            tally.merge(slot.itemId, slot.consumed, Integer::sum);
            any = true;
        }
        return any;
    }

    /**
     * Consume-ledger tally for the Stamp step's committed reagents ({@code StationStepHandlers
     * .StampHandler}): the anvil's Enhance ritual drains its sharpened bars via {@code Stamp
     * .Reagents} (never a {@code Consume} step), so without this the end-of-session summary showed
     * the enhancement stat / durability rows but NO consumed row for the reagents the ritual ate.
     * Routes the REAL drained stacks ({@code consumeReagent}'s per-slot reads, already computed for
     * restore-on-failure) into the SAME {@code s.consumedItems} ledger {@link #tallyResourceConsumption}
     * / the implicit-program {@code Consume} step feed, so {@link #ledgerRows} renders one
     * {@code SummaryRow.Kind.CONSUMED} row per input stack through the existing pipeline.
     */
    static void tallyConsumedStacks(@Nonnull StationSession s, @Nonnull List<ItemStack> stacks) {
        List<ConsumedSlot> slots = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (stack != null && stack.getItemId() != null && stack.getQuantity() > 0) {
                slots.add(new ConsumedSlot(stack.getItemId(), stack.getQuantity()));
            }
        }
        mergeConsumedSlots(s.consumedItems, slots);
    }

    /**
     * Item-ledger tally for a {@code ResourceTypeId} ("any log" family) consume: the
     * transactional {@code removeResource} call returns which concrete item id(s) it actually
     * drained via each {@link ResourceSlotTransaction}'s pre-removal stack.
     */
    static void tallyResourceConsumption(@Nonnull StationSession s, @Nullable ResourceTransaction tx,
                                                 @Nonnull String resourceTypeId) {
        List<ConsumedSlot> slots = new ArrayList<>();
        if (tx != null) {
            for (ResourceSlotTransaction slotTx : tx.getList()) {
                if (slotTx != null && slotTx.succeeded() && slotTx.getConsumed() > 0) {
                    ItemStack before = slotTx.getSlotBefore();
                    slots.add(new ConsumedSlot(before != null ? before.getItemId() : null, slotTx.getConsumed()));
                }
            }
        }
        tallyConsumedResource(s.consumedItems, slots, resourceTypeId);
    }

    /**
     * Opt-in idle practice cycle: NO conversion, NO loot roll - just the cycle presentation plus
     * the (idle-scaled) contribution forwarding. Threads the RESOLVED action
     * (FIX ROUND, the same correction as the real-cycle path in {@link #dispatchProgram}) so a
     * multi-action station's idle practice reads ITS running action's {@code Work}/
     * {@code Presentation}, not the station-level default.
     */
    private boolean runIdleCycle(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
                                 @Nonnull CommandBuffer<EntityStore> commandBuffer,
                                 @Nonnull ActionResolver.ResolvedAction action, @Nonnull Player player) {
        // An idle cycle scales the same way a real one does, off its own fresh snapshot (no cycle
        // program ran to build one): amount x idleFraction x contributionScale.
        FactorLookup snapshot = FactorRegistryImpl.getInstance().snapshotFor(
                buildFactorContext(s, store, player, action, s.cyclesDone + 1));
        double scale = ContributionScaling.multiplier(action.getContributionScale(), snapshot::resolve);
        onCycleCompleted(s, store, commandBuffer, action, true, s.cyclesDone, scale);

        Vector3d blockPos = new Vector3d(s.blockX + 0.5, s.blockY + 0.5, s.blockZ + 0.5);
        emitMoment(store, s, StationFlairs.MOMENT_CYCLE, action.getPresentation(), blockPos);
        s.cyclesDone++;
        return true;
    }

    /**
     * Fires {@code StationCycleCompletedEvent}: forwards this cycle's
     * {@code Work.PerCycleContributions}, PRE-SCALED, plus the multiplier that was applied. Whichever
     * mod declared a channel decides what a post on it means; this engine never interprets one.
     *
     * <p><b>Scaling order, applied here and documented on the event:</b>
     * {@code amount x Work.Idle.Fraction (idle cycles only) x contributionScale}. The engine
     * pre-scales so a listener cannot forget to multiply (under-award) or multiply again
     * (over-award); {@code contributionScale} rides the event for DISPLAY only. A one-shot
     * {@code Roll.Grants.Contributions} find bypasses BOTH and rides its own list verbatim.
     *
     * <p>{@code commandBuffer} is GUARANTEED non-null here: both call sites (the real-cycle path
     * in {@link #runRealCycle} and the idle-cycle path in {@link #runIdleCycle}) run inside the
     * per-world frame drain ({@link #tickFrameOnce}), which always holds a live {@code
     * CommandBuffer} for the current tick (critique fix, binding - see the event's own javadoc).
     */
    private static void onCycleCompleted(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull ActionResolver.ResolvedAction action,
            boolean idle, int cycleIndex, double contributionScale) {
        // Fold any Action-targeted ExtensionAsset contributions into the forwarded list so an
        // extension authoring a genuinely-new one reaches a listener exactly as if it were authored
        // inline on Work.PerCycleContributions. Append-only over the base, never a re-add of a
        // (Channel, Param) pair the base already posts (that would double it - the validator warns).
        Contribution[] merged = action.getWork() != null ? action.getWork().getPerCycleContributions() : null;
        String actionTarget = actionTargetIdFor(s, action.getActionId());
        if (actionTarget != null) {
            merged = ExtensionCatalog.getInstance().applyToActionContributions(s.stationId, actionTarget, merged);
        }
        List<StationContribution> perCycle = contributionsFrom(merged, idle, s.idleFraction, contributionScale);
        // A one-shot Roll.Grants.Contributions find rides its OWN list, never the scaled one - it
        // must not pick up the idle fraction or the contribution scale (both pre-applied above).
        // Drained here so each grant is forwarded exactly once.
        List<StationContribution> oneShot = s.pendingOneShotContributions.isEmpty()
                ? List.of() : List.copyOf(s.pendingOneShotContributions);
        s.pendingOneShotContributions.clear();
        StationEvents.fireCycleCompleted(store, commandBuffer, s.playerRef, s.playerUuid, s.sessionId,
                s.stationId, action.getActionId(), cycleIndex, idle, perCycle, oneShot, contributionScale,
                drainCycleSocketCounts(s));
    }

    /**
     * Drains the session's buffered per-socket produce counts for the completing cycle into the
     * immutable map {@code StationCycleCompletedEvent.socketCounts()} carries - empty, never null,
     * for a cycle whose committed produce landed nothing in custody (the pure inventory route, or
     * an idle cycle). Mirrors the one-shot contribution drain beside it: cleared here so each
     * cycle's counts are forwarded exactly once.
     */
    @Nonnull
    static Map<String, Integer> drainCycleSocketCounts(@Nonnull StationSession s) {
        if (s.pendingCycleSocketCounts.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> counts = Map.copyOf(s.pendingCycleSocketCounts);
        s.pendingCycleSocketCounts.clear();
        return counts;
    }

    /**
     * The forwarded {@code Work.PerCycleContributions} for one cycle-completed event, over an
     * already-resolved (extension-merged) array. Scaling order:
     * {@code amount x idleFraction (idle cycles only) x contributionScale}.
     *
     * <p>The per-cycle filter is deliberately WEAKER than {@code Contribution.isPostable()} (the
     * one-shot grants-site gate): only a blank {@code Channel} is skipped, and a null
     * {@code Amount} reads as {@code 0.0}. A zero-amount per-cycle entry therefore still reaches a
     * listener, which is what lets it render as a visible zero row in a session breakdown instead
     * of silently vanishing.
     */
    @Nonnull
    static List<StationContribution> contributionsFrom(@Nullable Contribution[] posts, boolean idle,
            double idleFraction, double contributionScale) {
        if (posts == null || posts.length == 0) {
            return List.of();
        }
        List<StationContribution> out = new ArrayList<>(posts.length);
        for (Contribution c : posts) {
            if (c == null || c.getChannel() == null || c.getChannel().isBlank()) {
                continue;
            }
            double amount = c.getAmount() != null ? c.getAmount() : 0.0;
            if (idle) {
                amount *= idleFraction;
            }
            out.add(new StationContribution(c.getChannel(), c.getParam(), amount * contributionScale));
        }
        return out;
    }

    /**
     * The running action's EFFECTIVE contribution {@code Param}s keyed by channel: the action's own
     * {@code Work.PerCycleContributions} PLUS whatever an {@code Action}-targeted
     * {@code ExtensionAsset} appends, through the same {@code applyToActionContributions} merge the
     * cycle-completed event and the api station view read. Resolving the raw base here left an
     * extension-declared {@code Param} invisible to a no-{@code Param} factor read while the very
     * same pair was already riding the cycle event - one channel vocabulary, two answers.
     *
     * <p>{@code actionTargetId} is the caller's already-resolved {@code Target:{Action}} identity
     * ({@code null} for the implicit action of a no-{@code Actions} station, which an Action target
     * deliberately never reaches); {@code stationId} is what decides whether a station-SCOPED
     * extension applies. Both are values every call site already holds.
     */
    @Nonnull
    static Map<String, List<String>> contributionParams(@Nullable String stationId,
            @Nullable String actionTargetId, @Nullable StationAsset.Work work) {
        Contribution[] posts = work != null ? work.getPerCycleContributions() : null;
        if (actionTargetId != null) {
            posts = ExtensionCatalog.getInstance().applyToActionContributions(stationId, actionTargetId, posts);
        }
        return contributionParams(posts);
    }

    /**
     * The PURE keyed projection of an already-resolved contribution array, in authoring order (for
     * {@link FactorContext#contributionParams(String)}). Channel keys are lowercased by
     * {@code FactorContext} itself on copy; a blank {@code Param} is dropped, so a channel posted to
     * with no params answers an empty list rather than disappearing.
     */
    @Nonnull
    private static Map<String, List<String>> contributionParams(@Nullable Contribution[] posts) {
        if (posts == null || posts.length == 0) {
            return Map.of();
        }
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (Contribution c : posts) {
            if (c == null || c.getChannel() == null || c.getChannel().isBlank()) {
                continue;
            }
            List<String> params = out.computeIfAbsent(c.getChannel(), k -> new ArrayList<>());
            if (c.getParam() != null && !c.getParam().isBlank()) {
                params.add(c.getParam());
            }
        }
        return out;
    }

    /**
     * The {@code Cycle}-trigger Bonus pass for an AUTHORED step program's completed pass. The
     * implicit convert program reaches the same moment through its own embedded Roll phase; an
     * authored program has none, so without this an action's {@code Bonus} was live under one
     * program shape and inert under the other, for no reason an author could see.
     * {@code Trigger: Cycle} means THE action's cycle-completed moment, whatever program shape it
     * runs.
     *
     * <p>Same snapshot, same {@link #applyGrantResult} handoff, and the same effective
     * {@link #effectiveBonus} the other two routes read. {@code Grants.OutputItems} is the one
     * thing that still lands nowhere here: an authored program has no single cycle output to add
     * items to ({@code s.cycleOutputItemId} stays null and
     * {@link #grantBonusOutputItems} no-ops), which is exactly what the
     * {@code LOOT_OUTPUT_ITEMS_NO_CYCLE_OUTPUT} validator warning tells the author at authoring
     * time. Every OTHER grant kind - droplists, commands, effects, contributions, the reached
     * floor's presentation - now applies.
     */
    private static void rollCycleBonus(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nullable CommandBuffer<EntityStore> commandBuffer,
            @Nonnull StationAsset asset, @Nonnull ActionResolver.ResolvedAction action, @Nonnull Player player,
            @Nonnull FactorLookup snapshot, int cycleIndex) {
        LootEngine.Resolved resolved = StationLootEngine.resolve(effectiveBonus(asset, action));
        if (resolved.rolls().isEmpty() && resolved.pools().isEmpty()) {
            return;
        }
        StationLootEngine.GrantResult result = StationLootEngine.rollAndGrant(resolved,
                StationLootEngine.TRIGGER_CYCLE, snapshot, player,
                s.playerRef, s.stationId, action.getActionId(), cycleIndex, commandBuffer, store,
                s.blockX, s.blockY, s.blockZ);
        applyGrantResult(s, store, commandBuffer, player, result);
    }

    /**
     * The Completion-trigger Bonus pass (non-silent, {@code cyclesDone >= 1}): runs BEFORE
     * {@link #showSessionSummary} in {@link #stop} so any items it grants still appear in the
     * session's item ledger. Reads the SESSION's own action - the same {@code Bonus} group the
     * per-cycle pass reads, just filtered to the {@code Completion} trigger.
     */
    private void rollCompletionLoot(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nullable CommandBuffer<EntityStore> commandBuffer) {
        StationAsset asset = StationCatalog.getInstance().getStation(s.stationId);
        if (asset == null || s.actionId == null) {
            return;
        }
        ActionResolver.ResolvedAction action = ActionResolver.resolve(asset, s.actionId);
        // A pool names no trigger, so a completion pass evaluates this action's Completion-trigger
        // rolls only; its tables' pools were drawn on the cycles that ran.
        LootEngine.Resolved resolved = StationLootEngine.resolve(effectiveBonus(asset, action));
        if (resolved.rolls().isEmpty()) {
            return;
        }
        Player player = store.getComponent(s.ref, Player.getComponentType());
        if (player == null) {
            return;
        }
        FactorLookup snapshot = FactorRegistryImpl.getInstance().snapshotFor(buildFactorContext(s, store, player, action, s.cyclesDone));
        StationLootEngine.GrantResult result = StationLootEngine.rollAndGrant(resolved,
                StationLootEngine.TRIGGER_COMPLETION, snapshot, player,
                s.playerRef, s.stationId, s.actionId, s.cyclesDone, commandBuffer, store,
                s.blockX, s.blockY, s.blockZ);
        applyGrantResult(s, store, commandBuffer, player, result);
    }

    /**
     * Folds a {@link StationLootEngine.GrantResult} into the session's item ledger, plays every
     * reached floor's {@code Presentation} through {@link #emitMoment} on {@link
     * StationFlairs#MOMENT_RARE_FIND}, and fires a round-5 item-specific GOLD "what you gained"
     * notification ({@link #notifyItemGain}, {@code lucky=true}) per distinct granted item id -
     * REPLACES the old generic {@code ui.station.lucky}/{@code ui.station.rare_find}
     * toasts (design 4.5.1), which no longer fire from here.
     *
     * <p><b>One api {@code StationOutputProducedEvent} per grant pass, LAST.</b> Every stack the
     * pass put into the worker's hands (the bonus output as the count that landed, then every
     * {@code Items}/{@code DropLists} stack) goes through {@link #fireOutputProduced} with a null
     * socket, after the cues and the notifications, so a listener sees a batch the player has
     * already been told about. All three routes into this method report that way (the per-cycle
     * {@code Roll} phase, {@link #rollCycleBonus}, {@link #rollCompletionLoot}); a pass that
     * landed nothing fires nothing, and a {@code Commands} payout is never in the batch because the
     * engine cannot know what a command gave.
     */
    static void applyGrantResult(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nullable CommandBuffer<EntityStore> commandBuffer,
            @Nullable Player player, @Nonnull StationLootEngine.GrantResult result) {
        if (!result.anyGranted()) {
            return;
        }
        refundInputs(s, store, commandBuffer, player, result.getInputRefund());
        int bonusLanded = grantBonusOutputItems(s, store, commandBuffer, player, result.getOutputItems());
        // Per-roll origin: an item a roll authored Expected paid is the moment's expected payout
        // (a wage, a return) and reads as ORDINARY produced output, on the plain item row and the
        // produced ledger row; everything else a pass paid is a find, the gold row. Every table
        // authored before the knob existed has no Expected roll, so its rows are what they were.
        for (Map.Entry<String, Integer> e : result.getExpectedItems().entrySet()) {
            s.producedItems.merge(e.getKey(), e.getValue(), Integer::sum);
        }
        for (Map.Entry<String, Integer> e : result.getFoundItems().entrySet()) {
            s.luckItems.merge(e.getKey(), e.getValue(), Integer::sum);
        }
        StationFinds.record(store, s.ref, result);
        // A rpgstations:contribution reward buffers its one-shot post for THIS cycle's completed
        // event, which forwards them on oneShotContributions. The pass only ever collects them under
        // a Cycle trigger, so a Completion-trigger roll never queues one nothing would drain. Every
        // entry here already passed Contribution#isPostable (non-blank channel, positive amount).
        for (Contribution post : result.getContributions()) {
            s.pendingOneShotContributions.add(
                    new StationContribution(post.getChannel(), post.getParam(), post.getAmount()));
        }
        // A CUE is a moment id, so each one plays through the same emitMoment funnel every other
        // station moment does - which means the action's own Moments entry for that id, plus every
        // applicable flair overlay, gets its say. Passing a null base is what hands the resolution
        // to that map: the loot layer names the moment, this engine decides what it sounds like.
        Vector3d blockPos = new Vector3d(s.blockX + 0.5, s.blockY + 0.5, s.blockZ + 0.5);
        for (String cue : result.getCues()) {
            emitMoment(store, s, cue, null, blockPos);
        }
        if (s.playerRef != null) {
            for (String itemId : result.getExpectedItems().keySet()) {
                notifyItemGain(s, itemId);
            }
            for (Map.Entry<String, Integer> e : result.getFoundItems().entrySet()) {
                notifyLuckyFind(s, e.getKey(), e.getValue());
            }
        }
        // F1 (decision 51d): every granted Roll's Grants.Effects[] now goes LIVE - apply each native
        // EntityEffect on the player and TRACK it on the session, exactly like a Presentation.Effect
        // (emitMoment). BOTH roll routes (per-cycle step Roll + Completion) fold through
        // applyGrantResult, so this ONE site covers both apply calls - but the TWO ROUTES HAVE
        // DIFFERENT TEARDOWN SEMANTICS, by design (arc-close MIN-1, maintainer-ruled, not a bug):
        //   - Per-cycle route (rollPhase, mid-WORKING): tracked BEFORE this session's own stop() ever
        //     runs, so the appliedEffects teardown below (stop()'s removeAll, well before this
        //     method's own completion-route call site) strips it when the session ends.
        //   - Completion route (rollCompletionLoot): invoked from INSIDE stop() itself, AFTER that
        //     same appliedEffects.removeAll teardown already ran - so a completion-trigger effect is
        //     tracked here but NEVER stripped by this stop() call. That is deliberate: a
        //     completion-trigger effect is an end-of-work FINISHING REWARD meant to persist for its
        //     own authored/asset duration (running teardown after it would immediately no-op the
        //     reward, defeating the point of granting one) - it is not session-scoped like the
        //     per-cycle route's effects. Do not reorder stop()'s teardown/rollCompletionLoot call
        //     order to "fix" this; it is the intended contract.
        // Fail-closed (a missing/invalid ref or effect id no-ops via NativeEffectUtil).
        if (s.ref != null && s.ref.isValid() && !result.getEffectGrants().isEmpty()) {
            applyAndTrackEffects(result.getEffectGrants(), s.ref, s.appliedEffects,
                    (effectId, durMs) -> durMs != null && durMs > 0
                            ? NativeEffectUtil.applyFor(store, s.ref, effectId, durMs / 1000f, OverlapBehavior.OVERWRITE)
                            : NativeEffectUtil.apply(store, s.ref, effectId));
        }
        fireOutputProduced(s, store, null, null, grantPassBatch(s, bonusLanded, result.getDropListItems()));
    }

    /**
     * The stacks one grant pass put into the worker's hands, as fresh copies for the output
     * event: the cycle's own bonus output first (the LANDED count, under the cycle's primary
     * output id), then one stack per distinct item id the pass paid through {@code Items} and
     * {@code DropLists}, in the order the pass tallied them. Empty when nothing landed, which is
     * what keeps the funnel silent for a pass that paid only a command or an effect.
     */
    @Nonnull
    static List<ItemStack> grantPassBatch(@Nonnull StationSession s, int bonusLanded,
            @Nonnull Map<String, Integer> paidItems) {
        List<ItemStack> batch = new ArrayList<>();
        if (bonusLanded > 0) {
            addOutputStack(batch, s.cycleOutputItemId, bonusLanded);
        }
        for (Map.Entry<String, Integer> e : paidItems.entrySet()) {
            addOutputStack(batch, e.getKey(), e.getValue() == null ? 0 : e.getValue());
        }
        return batch;
    }

    /** One stack into a grant-pass batch; a blank id, a non-positive count or an unknown item adds nothing. */
    private static void addOutputStack(@Nonnull List<ItemStack> batch, @Nullable String itemId, int count) {
        if (itemId == null || itemId.isBlank() || count <= 0) {
            return;
        }
        try {
            batch.add(new ItemStack(itemId, count));
        } catch (Throwable t) {
            Log.fine("STATION grant-pass output stack skipped for '" + itemId + "': " + t.getMessage());
        }
    }

    /**
     * Grants the ADDITIVE items of THIS cycle's primary output a Bonus roll's
     * {@code Grants.OutputItems} handed over, through the same {@code util.ItemGrantUtil} seam every
     * other station grant uses, and folds them into BOTH the produced ledger and the produced row's
     * yield breakdown - so the summary reads "deterministic yield plus what the rolls added".
     *
     * <p>{@code tally} is the cycle's FRACTIONAL sum across every roll that granted, resolved to
     * whole items HERE, once ({@link OutputItemResolver}: the whole part always, plus one more at
     * the leftover fraction's probability). One resolution per cycle rather than one per roll is
     * what makes two rolls paying {@code 0.5} each average a whole item; the ledger, the yield
     * breakdown, and the toast then all report the count that actually LANDED
     * ({@link OutputItemResolver#reportable} folds the grant outcome into the rolled count), since
     * that is what the player received.
     *
     * <p>Deliberately SILENT: these are more of the item the cycle was already producing, and the
     * produce phase's own gain notification already fired for it - a second toast per cycle would be
     * noise. The summary's produced row (and its breakdown line) is where the extra shows up.
     *
     * <p>A no-op when the cycle has no primary output to add to (an authored Steps program, whose
     * "cycle output" is undefined - {@code LOOT_OUTPUT_ITEMS_NO_CYCLE_OUTPUT} flags that authoring)
     * or when nothing was granted. That no-op is load-bearing rather than defensive: an authored
     * program's completed pass DOES run the action's {@code Cycle}-trigger Bonus rolls, so an
     * {@code OutputItems} amount genuinely reaches here with no item id to spend it on, and must
     * fail quietly instead of grabbing a stale one.
     *
     * @return the count that LANDED (inventory or ground), {@code 0} on every no-op and every
     *         failure, so the caller can put exactly what the player received on the output event
     */
    static int grantBonusOutputItems(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nullable CommandBuffer<EntityStore> commandBuffer, @Nullable Player player, double tally) {
        int count = OutputItemResolver.resolve(tally, () -> ThreadLocalRandom.current().nextDouble());
        if (count <= 0) {
            return 0;
        }
        String itemId = s.cycleOutputItemId;
        if (itemId == null || itemId.isBlank() || player == null) {
            Log.fine("STATION Bonus OutputItems had no cycle output to add to at station '" + s.stationId + "'");
            return 0;
        }
        int reported;
        try {
            boolean landed = ItemGrantUtil.grantOrDrop(player, new ItemStack(itemId, count), commandBuffer, store,
                    s.blockX, s.blockY, s.blockZ);
            // The rolled count and the RECEIVED count are different facts, folded in one pure place
            // (OutputItemResolver#reportable) so the ledger, the yield breakdown, and the toast below
            // can never disagree about which of the two they are showing.
            reported = OutputItemResolver.reportable(count, landed);
        } catch (Throwable t) {
            Log.fine("STATION Bonus OutputItems grant failed: " + t.getMessage());
            return 0;
        }
        if (reported <= 0) {
            // Nowhere to put it and the ground drop failed too: the items do not exist, so
            // they must not be tallied into the session summary as produced.
            Log.warn("STATION bonus output lost - no inventory room and drop failed for '" + itemId + "'");
            return 0;
        }
        s.producedItems.merge(itemId, reported, Integer::sum);
        StationSession.YieldBreakdown breakdown = s.producedYield.get(itemId);
        if (breakdown != null) {
            breakdown.addBonus(reported);
        }
        // Count the bonus on the player's row too. The Produce phase reports only the recipe's own
        // deterministic Yield, so without this a cycle that granted one base plank plus four from
        // the tool ladder counted a single plank - the row under-counted every bonus this station
        // pays, which reads as the reward not working rather than the count being wrong. Not a
        // lucky find: this is ordinary output of the cycle, just more of it.
        if (s.playerRef != null) {
            notifyItemGain(s, itemId);
        }
        return reported;
    }

    /**
     * The injectable per-effect apply seam for {@link #applyAndTrackEffects} - returns whether the
     * effect actually applied, so only a SUCCESS is tracked. Production passes a {@link
     * NativeEffectUtil} lambda; a fixture test passes a fake, letting the "granted effect lands in
     * the tracked list, teardown clears it" contract be verified without a live effect asset map
     * (constructing an {@code EntityEffect} throws outside a running server).
     */
    @FunctionalInterface
    interface EffectApplier {
        boolean apply(@Nonnull String effectId, @Nullable Long durationMs);
    }

    /**
     * Applies every granted {@link EffectRef} through {@code applier} and tracks each SUCCESS on
     * {@code tracker}, so the session's {@code stop()} teardown ({@link AppliedEffectTracker#removeAll})
     * removes them (decision 51d, mirroring a {@code Presentation.Effect}'s live path). A blank-id ref
     * is skipped; a failed apply is never tracked. Pure over the applier seam (unit-tested with a fake
     * applier + the null-ref tracker stand-in).
     */
    static void applyAndTrackEffects(@Nonnull List<EffectRef> effects, @Nonnull Ref<EntityStore> ref,
            @Nonnull AppliedEffectTracker tracker, @Nonnull EffectApplier applier) {
        for (EffectRef effect : effects) {
            if (effect == null || !effect.hasId()) {
                continue;
            }
            if (applier.apply(effect.getId(), effect.getDurationMs())) {
                tracker.track(ref, effect.getId());
            }
        }
    }

    /**
     * Per-cycle api {@link FactorContext} for the built-in {@code rpgstations:} factors ({@code
     * api.impl.FactorRegistryImpl#registerBuiltins}) plus every other registered provider: session
     * seconds elapsed, the cycle index, and the currently-held item's tool power / quality / item
     * level / durability percent, all read fresh each cycle rather than snapshotted at engage.
     *
     * <p>ALWAYS action-anchored: the running action owns the tool gate and the contribution
     * channels, so the context reports ITS id and ITS EFFECTIVE channels - extension-appended
     * entries included, exactly as the completed cycle will post them
     * ({@link #contributionParams(String, String, StationAsset.Work)}). {@code cycleIndex} is the ATTEMPT
     * index ({@code s.cyclesDone + 1}, computed before {@code s.cyclesDone} itself advances) so a
     * Roll step's factor context sees the cycle it is actually running, not the last COMPLETED one.
     */
    @Nonnull
    private static FactorContext buildFactorContext(@Nonnull StationSession s, @Nullable Store<EntityStore> store,
            @Nonnull Player player, @Nonnull ActionResolver.ResolvedAction action, int cycleIndex) {
        long sessionSeconds = Math.max(0L, (System.currentTimeMillis() - s.startedAtMs) / 1000L);
        return FactorContext.builder()
                .store(store)
                .playerRef(s.playerRef)
                .playerId(s.playerUuid)
                .stationId(s.stationId)
                .actionId(action.getActionId())
                .sessionSeconds(sessionSeconds)
                .cycleIndex(cycleIndex + s.carriedCycles)
                .toolPower(resolveHeldToolPower(player, action.getTool()))
                .toolDurabilityPercent(resolveHeldToolDurabilityPercent(player))
                .toolPowers(resolveHeldToolPowers(player))
                .toolQuality(resolveHeldToolQuality(player))
                .toolItemLevel(resolveHeldToolItemLevel(player))
                .contributions(contributionParams(s.stationId, actionTargetIdFor(s, action.getActionId()),
                        action.getWork()))
                .item(s.factorItem)
                .build();
    }

    /**
     * The action's composed PACE: its own {@code Pace} (ladder, clamp and stretch) plus every
     * matching extension's own ladder, stretch and narrowing clamp, gathered once per dispatch and
     * resolved once per step entry by the composite handler ({@link StationPacing}).
     * {@link StationPacing.Composed#NONE} for an action nothing paces, so the classic loop pays
     * nothing for the knob.
     */
    @Nonnull
    static StationPacing.Composed effectivePace(@Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action) {
        String target = ActionResolver.actionTargetId(asset, action.getActionId());
        if (target == null) {
            return action.getPace() == null ? StationPacing.Composed.NONE
                    : new StationPacing.Composed(action.getPace(), List.of());
        }
        ExtensionCatalog extensions = ExtensionCatalog.getInstance();
        StationPacing.Composed composed = new StationPacing.Composed(action.getPace(),
                extensions.paceLaddersFor(asset.getId(), target), extensions.paceStretchFor(asset.getId(), target),
                extensions.paceClampsFor(asset.getId(), target));
        return composed.isNeutral() && action.getPace() == null ? StationPacing.Composed.NONE : composed;
    }

    /**
     * The piece the work is ABOUT, for the factor context's item leaf: the metadata-bearing unique
     * stack in the addressed socket when one stands there, else a bare one-count stack of the
     * oldest item in that pile the conversion's first input accepts (a count pile's "piece" is its
     * material), else null. {@code socketOverride} is the ritual queue's current socket.
     */
    @Nullable
    static ItemStack pieceInCustody(@Nullable StationCustodyClaim claim, @Nonnull List<Custody.ResolvedSocket> sockets,
            @Nullable String socketOverride, @Nullable Ingredient[] inputs) {
        if (claim == null) {
            return null;
        }
        Ingredient first = inputs != null && inputs.length > 0 ? inputs[0] : null;
        String socketId = StationCustody.socketIdFor(first != null ? first.getSocket() : null, socketOverride, sockets);
        ItemStack unique = claim.uniqueStack(socketId);
        if (unique != null) {
            return unique;
        }
        String itemId = StationCustody.firstMatchingInPile(claim.items(socketId),
                first != null ? liveIngredientMatcher(first) : id -> true);
        return itemId != null ? bareStack(itemId) : null;
    }

    /**
     * The inventory route's "piece": a bare stack of the conversion's first input when it names an
     * exact item, else null (a family or tag input names no one item until the drain picks it).
     */
    @Nullable
    static ItemStack pieceFromInventoryInput(@Nullable Ingredient[] inputs) {
        Ingredient first = inputs != null && inputs.length > 0 ? inputs[0] : null;
        return first != null && first.hasItemRoute() ? bareStack(first.getItemId()) : null;
    }

    /** A one-count stack of {@code itemId}, or null when the engine cannot build one (never a throw on the work thread). */
    @Nullable
    private static ItemStack bareStack(@Nullable String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return null;
        }
        try {
            return new ItemStack(itemId, 1);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * The held tool's power for the station's effective gather type ({@code Tool.Gather.GatherType}
     * only). 0 when no gather type resolves or no matching spec is held.
     */
    private static double resolveHeldToolPower(@Nonnull Player player, @Nullable StationAsset.Tool tool) {
        StationAsset.Tool.Gather gather = tool != null ? tool.getGather() : null;
        String gatherType = gather != null ? gather.getGatherType() : null;
        if (gatherType == null || gatherType.isBlank()) {
            return 0.0;
        }
        ItemStack held = PlayerAccess.activeHotbarItem(player);
        Item item = held != null ? held.getItem() : null;
        ItemTool itemTool = item != null ? item.getTool() : null;
        ItemToolSpec[] specs = itemTool != null ? itemTool.getSpecs() : null;
        return StationToolScaling.heldPowerFor(toolPowers(specs), gatherType);
    }

    /**
     * The active hotbar item's RARITY as the native {@code ItemQuality.QualityValue} the referenced
     * quality asset authors ({@code hytale:tool_quality}); 0 when nothing is held or the item
     * names no quality.
     *
     * <p>Read through the ONE shared item reader ({@link StationToolReadings} over the library's
     * {@code ItemReadings}): the held ITEM's current quality value, the number that actually orders
     * qualities (0 = lowest) and the only one a pack-added tier participates in, floored at 0 so
     * the engine's own {@code -1} default quality can never drag a weighted formula below an
     * authored {@code Junk} tier. Never the index the held STACK carries: that is
     * {@code hytale:item_quality}'s reading of the placed piece, a different question.
     *
     * <p>Fully guarded: this runs per cycle on the world thread, and a quality lookup is never
     * worth failing a work cycle over.
     */
    private static double resolveHeldToolQuality(@Nonnull Player player) {
        return StationToolReadings.quality(PlayerAccess.activeHotbarItem(player));
    }

    /**
     * The active hotbar item's native {@code ItemLevel} ({@code hytale:tool_item_level}); 0 when
     * nothing is held. The fine-grained third tool axis - see {@code FactorContext#toolItemLevel()}
     * for why it is a tiebreaker rather than a primary one. Read through the shared item reader
     * like its two siblings.
     */
    private static double resolveHeldToolItemLevel(@Nonnull Player player) {
        return StationToolReadings.itemLevel(PlayerAccess.activeHotbarItem(player));
    }

    /** The active hotbar item's durability percent [0,100]; 100 when no item held or it tracks no durability. */
    private static double resolveHeldToolDurabilityPercent(@Nonnull Player player) {
        return StationToolReadings.durabilityPercent(PlayerAccess.activeHotbarItem(player));
    }

    /**
     * The standalone-rich end-of-session summary panel ({@code ui.StationSummaryHud}, design
     * section 4.1/4.3): title + a cycles-only body + every registered {@code SummaryEnricher}'s
     * extra rows PREPENDED before the engine's own item ledger (design section 3.2/7.2-7.3 - a
     * listening mod's own progress rows land here) + a post-build {@code decorate} pass for
     * cross-jar theming. Falls back to the classic {@code NotificationUtil} toast (cycles-only
     * body, no ledger rows - a text toast has no icon slot) on a settings-disabled HUD, an
     * unregistered instance, or a push failure.
     *
     * <p>A run that ended ITSELF ({@link #holdsSummaryOpen}) leaves its panel up instead of timing
     * it out, and {@link #parkHeldSummary} watches for the worker to step away from where it left
     * them. The timed lifetime then runs from that moment, so the totals of a run that finished
     * while nobody was watching are still there when whoever ran it comes back.
     */
    private void showSessionSummary(@Nonnull StationSession s, @Nullable Store<EntityStore> store,
            @Nonnull StopReason reason) {
        if (s.playerRef == null) {
            return;
        }
        Message title = RpgMsg.tr("ui.station.summary.title");
        Message body = RpgMsg.tr("ui.station.summary.cycles", s.cyclesDone);
        List<SummaryEnricher> enrichers = SummaryEnricherRegistryImpl.getInstance().enrichers();
        List<SummaryRow> extraRows = enricherRows(s, store, enrichers);
        Consumer<UICommandBuilder> decorateHook = enrichers.isEmpty() ? null : cmd -> decorate(s, cmd, enrichers);
        boolean hold = holdsSummaryOpen(reason) && store != null;
        long shown = StationSummaryHud.tryShow(s.playerRef, title, body, s.stationIconItemId, extraRows,
                ledgerRows(s), decorateHook, hold);
        if (shown == 0L) {
            toast(s.playerRef, body);
            return;
        }
        // A held panel with nobody watching for the walk-off would stay on screen forever, so a park
        // that could not happen (no transform to measure from, no resolvable world) hands the panel
        // its normal lifetime right here instead.
        if (hold && !parkHeldSummary(s, store, shown)) {
            StationSummaryHud.tryRelease(s.playerRef, shown);
        }
    }

    /**
     * PURE: does a stop of this kind leave its summary panel up until the worker steps away?
     *
     * <p>A run that ENDED ITSELF - the material ran out, a repeating program worked its inputs down,
     * a ritual completed, the bag filled up, the session hit its cap, the tool finally broke -
     * leaves a worker standing where they worked, quite often not at the keyboard at all, and a
     * panel that fades six seconds later is a result nobody ever reads. Those keep the summary on
     * screen until the worker leaves the spot, and the timed lifetime runs from that moment.
     *
     * <p>Every other stop keeps the plain timed lifetime, for one of three reasons: the worker ended
     * it under their own steam and is already looking elsewhere (crouching out, walking off,
     * swapping tools, taking a hit), there is nobody left to read it (death, a disconnect, the
     * server going down, a world change), or what the run needed went away underneath it (the
     * station, its anchor, its socket, its structure, the feature itself) - as does a run that
     * failed or was denied rather than finishing.
     */
    static boolean holdsSummaryOpen(@Nonnull StopReason reason) {
        return reason == StopReason.OUT_OF_INPUTS || reason == StopReason.INPUTS_EXHAUSTED
                || reason == StopReason.RITUAL_COMPLETE || reason == StopReason.INVENTORY_FULL
                || reason == StopReason.SESSION_CAP || reason == StopReason.TOOL_BROKEN;
    }

    /**
     * Parks a held panel until its worker steps away. The spot is where they are STANDING NOW, read
     * after the hold, the mount and the camera have all been released, so it is where the run
     * actually left them; the radius is the session's own walk-off radius, so "away" here means what
     * it meant while the work was running. Returns false when there is no spot to measure from or no
     * world to park in, which is the caller's cue to let the panel time out normally.
     */
    private boolean parkHeldSummary(@Nonnull StationSession s, @Nonnull Store<EntityStore> store, long generation) {
        if (s.playerRef == null || s.playerUuid == null || s.ref == null || !s.ref.isValid()
                || s.ref.getStore() != store) {
            return false;
        }
        TransformComponent transform = store.getComponent(s.ref, TransformComponent.getComponentType());
        Vector3d pos = transform != null ? transform.getPosition() : null;
        if (pos == null) {
            return false;
        }
        World world;
        try {
            world = WorldEvictors.worldOf(store);
        } catch (Throwable t) {
            Log.fine("STATION could not resolve the world for a held summary: " + t.getMessage());
            return false;
        }
        // One held panel per worker: whatever an earlier run parked goes now rather than riding
        // along until that worker next walks somewhere.
        releaseHeldSummary(s.playerUuid, world);
        return heldSummariesByWorld.queueFor(world).offer(new HeldSummary(s.playerRef, s.ref, s.playerUuid,
                generation, pos.x, pos.y, pos.z, s.maxMoveSq));
    }

    /**
     * Ends the hold on whatever panel this world holds for {@code playerUuid}, handing it the timed
     * lifetime it would have had at session end. The release is a no-op on a panel a newer summary
     * has already replaced, so this is safe to call whenever a worker's attention has clearly moved
     * on - starting another run, or parking a fresher panel.
     */
    private void releaseHeldSummary(@Nonnull UUID playerUuid, @Nonnull World world) {
        ConcurrentLinkedQueue<HeldSummary> queue = heldSummariesByWorld.peek(world);
        if (queue == null || queue.isEmpty()) {
            return;
        }
        Iterator<HeldSummary> it = queue.iterator();
        while (it.hasNext()) {
            HeldSummary held = it.next();
            if (held.playerUuid().equals(playerUuid)) {
                it.remove();
                StationSummaryHud.tryRelease(held.playerRef(), held.generation());
            }
        }
    }

    /**
     * Hands its normal lifetime back to every held panel in this world whose worker has stepped away
     * from the spot it was parked at - the panel is still readable on the way out rather than
     * blinking off mid-stride.
     *
     * <p>A worker who is gone (a stale ref, or one that has left this world) is released the same
     * way rather than dropped: arming the hide is the safe direction, since the alternative can pin
     * a panel on a client that nothing will ever clear it from. Runs BEFORE the session loop in
     * {@link #tickFrameOnce} and independently of it - a held panel belongs to a session that has
     * already stopped, and the world may by then hold no sessions at all.
     */
    private void drainHeldSummaries(@Nonnull World world, @Nonnull Store<EntityStore> store) {
        ConcurrentLinkedQueue<HeldSummary> queue = heldSummariesByWorld.peek(world);
        if (queue == null || queue.isEmpty()) {
            return;
        }
        Iterator<HeldSummary> it = queue.iterator();
        while (it.hasNext()) {
            HeldSummary held = it.next();
            if (heldSummaryStillAtSpot(held, store)) {
                continue;
            }
            it.remove();
            StationSummaryHud.tryRelease(held.playerRef(), held.generation());
        }
    }

    /** Whether a held panel's worker is still in this world and still inside its radius. */
    private static boolean heldSummaryStillAtSpot(@Nonnull HeldSummary held, @Nonnull Store<EntityStore> store) {
        Ref<EntityStore> ref = held.ref();
        if (!ref.isValid() || ref.getStore() != store) {
            return false;
        }
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        Vector3d pos = transform != null ? transform.getPosition() : null;
        return pos != null && withinHoldRadius(pos.x, pos.y, pos.z, held.x(), held.y(), held.z(), held.radiusSq());
    }

    /** PURE: is ({@code px},{@code py},{@code pz}) still within {@code radiusSq} of the parked spot? */
    static boolean withinHoldRadius(double px, double py, double pz, double x, double y, double z, double radiusSq) {
        double dx = px - x;
        double dy = py - y;
        double dz = pz - z;
        return dx * dx + dy * dy + dz * dz <= radiusSq;
    }

    /**
     * Every registered {@link SummaryEnricher}'s {@code rows()}, concatenated in registration
     * order. Never throws; a throwing enricher is skipped so the rest of the summary still
     * renders. Empty (zero-cost) when no enricher is registered.
     */
    @Nonnull
    private static List<SummaryRow> enricherRows(@Nonnull StationSession s, @Nullable Store<EntityStore> store,
            @Nonnull List<SummaryEnricher> enrichers) {
        if (enrichers.isEmpty()) {
            return List.of();
        }
        SummaryContext ctx = new SummaryContext(s.playerUuid, s.sessionId, s.stationId, s.cyclesDone,
                System.currentTimeMillis() - s.startedAtMs, store, s.playerRef);
        List<SummaryRow> out = new ArrayList<>();
        for (SummaryEnricher e : enrichers) {
            try {
                List<SummaryRow> rows = e.rows(ctx);
                if (rows != null) {
                    out.addAll(rows);
                }
            } catch (Throwable t) {
                Log.fine("STATION summary enricher rows() threw: " + t.getMessage());
            }
        }
        return out;
    }

    /**
     * The summary panel's post-build theming pass (design section 3.2): every enricher's {@code
     * decorate} writes against the panel's frame, the selector {@link
     * StationSummaryHud#decorateContext} hands out. Never throws; a throwing enricher is skipped.
     */
    private static void decorate(@Nonnull StationSession s, @Nonnull UICommandBuilder cmd,
            @Nonnull List<SummaryEnricher> enrichers) {
        SummaryDecorateContext ctx = StationSummaryHud.decorateContext(cmd, s.playerRef);
        for (SummaryEnricher e : enrichers) {
            try {
                e.decorate(ctx);
            } catch (Throwable t) {
                Log.fine("STATION summary enricher decorate() threw: " + t.getMessage());
            }
        }
    }

    /**
     * The item ledger for the summary panel: consumed items first, then produced, then luck
     * grants (bonus-copy + droplist), each carrying the native client-resolved item name
     * ({@link #itemNameMsg}).
     */
    @Nonnull
    private static List<StationSummaryHud.LedgerRow> ledgerRows(@Nonnull StationSession s) {
        List<StationSummaryHud.LedgerRow> rows = new ArrayList<>();
        for (Map.Entry<String, Integer> e : s.consumedItems.entrySet()) {
            Message line = RpgMsg.tr("ui.station.summary.item_consumed", itemNameMsg(e.getKey()), e.getValue());
            rows.add(new StationSummaryHud.LedgerRow(e.getKey(), e.getValue(), line, SummaryRow.Kind.CONSUMED));
        }
        for (Map.Entry<String, Integer> e : s.producedItems.entrySet()) {
            Message line = RpgMsg.tr("ui.station.summary.item_produced", itemNameMsg(e.getKey()), e.getValue());
            rows.add(new StationSummaryHud.LedgerRow(e.getKey(), e.getValue(), line, SummaryRow.Kind.PRODUCED,
                    yieldBreakdownLine(s.producedYield.get(e.getKey()))));
        }
        for (Map.Entry<String, Integer> e : s.luckItems.entrySet()) {
            Message line = Msg.cat(
                    RpgMsg.tr("ui.station.summary.item_produced", itemNameMsg(e.getKey()), e.getValue()),
                    Msg.raw(" "),
                    RpgMsg.tr("ui.station.summary.lucky"));
            rows.add(new StationSummaryHud.LedgerRow(e.getKey(), e.getValue(), line, SummaryRow.Kind.LUCKY));
        }
        rows.addAll(enhanceLedgerRows(s.enhanceOutcomes));
        return rows;
    }

    /**
     * The optional SECOND line under a PRODUCED ledger row: the per-cycle yield decomposition then
     * the cycle count, e.g. "1 base + 3 tool  x 12 cycles" explaining a 48-plank row.
     *
     * <p>Returns {@code null} - so the row collapses back to one line - whenever the yield did not
     * actually change the number ({@code Scale} neutral and no bonus reached) or nothing was
     * recorded. That is deliberate: a starter tool producing exactly its base yield gets NO second
     * line, so the line's presence is itself the signal that the tool is earning something.
     *
     * <p>Deliberately NOT applied to LUCKY, CONSUMED, or ENHANCE rows: none of those is a yield, and
     * a luck grant's quantity comes from a native drop list this engine does not decompose.
     */
    @Nullable
    private static Message yieldBreakdownLine(@Nullable StationSession.YieldBreakdown breakdown) {
        if (breakdown == null || !breakdown.changed || breakdown.cycles <= 0) {
            return null;
        }
        return RpgMsg.tr("ui.station.summary.produced_breakdown",
                formatYieldTerm(breakdown.basePerCycle()),
                formatYieldTerm(breakdown.bonusPerCycle()),
                breakdown.cycles);
    }

    /** Formats one breakdown term: a whole number drops its trailing {@code .0}, a rung keeps its fraction. */
    @Nonnull
    private static String formatYieldTerm(double amount) {
        double rounded = Math.round(amount * 100.0) / 100.0;
        return rounded == Math.rint(rounded)
                ? NumberFormatter.grouped((long) rounded) : String.valueOf(rounded);
    }

    /**
     * The enhance ledger rows for the summary panel (design section 9.5, phase 2 round-7 D-6):
     * per committed {@link StationEnhanceOutcome}, one row per {@link EnhanceLine} the registered
     * stamper reported, plus, when a stamp added max durability, ONE engine-owned durability row the
     * engine composes AND colors itself ({@link #ENHANCE_ROW_COLOR} - durability is RpgStations-native,
     * real even with no stamper registered). Extracted pure/static so it unit-tests without a live
     * session service; the icon is the enhanced item itself.
     *
     * <p>A line's {@code label()} renders VERBATIM when it has one - the mod that owns the stat
     * vocabulary owns its wording and its per-stat color, so no foreign stat vocabulary reaches this
     * engine. When it has none, the row still says the plain true thing: the stat's own id and the
     * points added to it. A row must never carry nothing - the ledger sends its text straight to the
     * client - and staying silent about a stat the ritual just applied would leave the player unable
     * to tell an enhancement from a failure.
     */
    @Nonnull
    static List<StationSummaryHud.LedgerRow> enhanceLedgerRows(@Nonnull List<StationEnhanceOutcome> outcomes) {
        List<StationSummaryHud.LedgerRow> rows = new ArrayList<>();
        for (StationEnhanceOutcome outcome : outcomes) {
            for (EnhanceLine line : outcome.lines()) {
                rows.add(new StationSummaryHud.LedgerRow(outcome.itemId(), line.points(),
                        enhanceStatLine(line), SummaryRow.Kind.ENHANCE));
            }
            if (outcome.durabilityAdded() > 0) {
                Message line = RpgMsg.tr("ui.station.summary.enhance_durability",
                        formatDurability(outcome.durabilityAdded())).color(ENHANCE_ROW_COLOR);
                rows.add(new StationSummaryHud.LedgerRow(outcome.itemId(),
                        (int) Math.round(outcome.durabilityAdded()), line, SummaryRow.Kind.ENHANCE));
            }
        }
        return rows;
    }

    /**
     * One enhance line's summary text: the provider's own styled label when it supplied one, else the
     * engine's plain report of the stat id and its points.
     *
     * <p>The fallback is deliberately unglamorous rather than absent. This engine owns no stat
     * vocabulary, so it cannot name what {@code Damage} or {@code Swing_Speed} means to a player - but
     * it does know that the ritual just wrote that many points of it, and saying so is strictly better
     * than an empty row on the one panel that reports what an enhancement did.
     */
    @Nonnull
    private static Message enhanceStatLine(@Nonnull EnhanceLine line) {
        Message label = line.label();
        if (label != null) {
            return label;
        }
        return RpgMsg.tr("ui.station.summary.enhance_stat", line.statId(),
                NumberFormatter.grouped(line.points())).color(ENHANCE_ROW_COLOR);
    }

    /** Formats a durability delta for the summary row: a whole number drops its trailing {@code .0}. */
    @Nonnull
    private static String formatDurability(double amount) {
        return amount == Math.rint(amount) ? NumberFormatter.grouped((long) amount) : String.valueOf(amount);
    }

    /**
     * The ONE presentation-playback choke point: every station moment funnels through here.
     * Resolves the effective presentation through {@link StationFlairs#effective} FIRST, then
     * plays {@code Sounds} (in authored order), {@code Particles}, and {@code Shake} - see
     * {@link Presentation.Shake}'s javadoc for the exact {@code CameraShakeService} parameter
     * shape this leaf was verified against (critique m6 binding fix). Shake needs the player
     * SPECIFICALLY (not "nearby players" like Sound3D/ModelParticleService), so it reads
     * {@code s.playerRef} rather than {@code targetPos}.
     *
     * <p><b>Leg F (design section 9.6):</b> {@code momentId} is an open STRING (see {@link
     * StationFlairs}'s well-known constants + {@link StationFlairs#stepMomentId}), and the flair
     * map resolved against is the UNION of the station's own inline {@code Flairs} with every
     * applicable standalone {@code asset.FlairAsset} ({@link #effectiveFlairs}).
     *
     * <p><b>SPECIFICITY WINS, resolved here.</b> {@code base} is whatever presentation the CALLER
     * already holds for this emission - a step's own, a reached loot floor's. When it holds none,
     * the running action's own {@code Moments} entry for {@code momentId} is used instead
     * ({@link StationSession#moments}, snapshotted at engage). That one rule is why an action can
     * author {@code Swing}/{@code Impact}/{@code Cycle}/{@code Completion} beside every other cue
     * and still never override a step that speaks for itself. Underneath whichever of those wins
     * sits the settings' engine-wide default for the same id ({@link SettingsCatalog#defaultMoment}),
     * per leaf through {@link Presentation#overlaid}: the winner's authored leaves stand, its
     * omitted leaves fall through to the default, and a moment nobody dressed still plays it.
     *
     * <p><b>{@code Presentation.DelayMs} is applied HERE, after the flair fold</b>, so the winning
     * presentation is the one whose timing is honored (a flair that re-times a moment re-times the
     * cue it actually replaced). A delayed cue is parked in this world's {@link #pendingMomentsByWorld}
     * queue with the RESOLVED presentation and played by {@link #drainPendingMoments}; an undelayed
     * one plays inline. A {@code Sounds} entry carrying its OWN offset is split off first into a
     * sound-only cue queued at the moment's delay PLUS its own, so per-sound timing needs no second
     * mechanism: everything lands on the one due-time core
     * ({@link #scheduleCueAt}/{@link #cueDue}), and there is exactly one scheduler in this engine.
     */
    static void emitMoment(@Nonnull Store<EntityStore> store, @Nonnull StationSession s,
                                   @Nonnull String momentId, @Nullable Presentation base,
                                   @Nonnull Vector3d targetPos) {
        // The settings' engine-wide default for this moment sits UNDER whatever the caller or the
        // action authored, per leaf (Presentation.overlaid): an authored leaf wins, an omitted one
        // falls through, and a moment nobody dressed still plays the owner's default.
        Presentation resolvedBase = Presentation.overlaid(SettingsCatalog.getInstance().defaultMoment(momentId),
                base != null ? base : actionMoment(s, momentId));
        Presentation p = StationFlairs.effective(resolvedBase, effectiveFlairs(s), momentId, s.playerUuid, s.stationId);
        if (p == null) {
            return;
        }
        for (Presentation offsetCue : offsetSoundCues(p)) {
            long cueDelay = offsetCue.effectiveDelayMs();
            if (!getInstance().queueDelayedMoment(store, s, momentId, offsetCue, targetPos, cueDelay)) {
                playMoment(store, s, offsetCue, targetPos);
            }
        }
        Presentation main = withoutOffsetSounds(p);
        if (!main.hasPlayableCue()) {
            return;
        }
        long delayMs = main.effectiveDelayMs();
        if (delayMs > 0 && getInstance().queueDelayedMoment(store, s, momentId, main, targetPos, delayMs)) {
            return;
        }
        playMoment(store, s, main, targetPos);
    }

    /**
     * The running action's own authored {@code Moments} entry for {@code momentId}, or null. The
     * session's snapshot is case-insensitive by construction, so one plain lookup answers under
     * any authored casing.
     */
    @Nullable
    static Presentation actionMoment(@Nonnull StationSession s, @Nonnull String momentId) {
        return s.moments == null ? null : s.moments.get(momentId);
    }

    /**
     * PURE: {@code p} with every {@code Sounds} entry that carries its OWN offset removed, because
     * those play as their own cues (see {@link #offsetSoundCues}). Returns {@code p} ITSELF when no
     * entry carries one, which is the shipped-content path and keeps it allocation-free.
     */
    @Nonnull
    static Presentation withoutOffsetSounds(@Nonnull Presentation p) {
        Presentation.SoundCue[] sounds = p.getSounds();
        if (!hasOffsetSound(sounds)) {
            return p;
        }
        List<Presentation.SoundCue> kept = new ArrayList<>(sounds.length);
        for (Presentation.SoundCue cue : sounds) {
            if (cue != null && cue.effectiveDelayMs() <= 0) {
                kept.add(cue);
            }
        }
        return Presentation.of(p.getTarget(), kept.isEmpty() ? null : kept.toArray(new Presentation.SoundCue[0]),
                p.getParticles(), p.getShake(), p.getInteraction(), p.getEffect(), p.getDelayMs());
    }

    /**
     * PURE: one sound-only cue per {@code Sounds} entry carrying its own offset, each already
     * holding its TOTAL delay ({@code Presentation.DelayMs + the entry's own}) as its own
     * {@code DelayMs}. The moment's delay offsets the moment; the entry's offsets that sound inside
     * it, so the two ADD - and the result is an ordinary delayed cue that needs no special handling
     * anywhere downstream. Empty (and allocation-free) when no entry carries an offset.
     */
    @Nonnull
    static List<Presentation> offsetSoundCues(@Nonnull Presentation p) {
        Presentation.SoundCue[] sounds = p.getSounds();
        if (!hasOffsetSound(sounds)) {
            return List.of();
        }
        long groupDelayMs = p.effectiveDelayMs();
        List<Presentation> out = new ArrayList<>(sounds.length);
        for (Presentation.SoundCue cue : sounds) {
            if (cue == null || cue.effectiveDelayMs() <= 0) {
                continue;
            }
            out.add(Presentation.of(p.getTarget(), new Presentation.SoundCue[] {Presentation.SoundCue.of(cue.getEventId())},
                    null, null, null, null, groupDelayMs + cue.effectiveDelayMs()));
        }
        return out;
    }

    /** PURE: whether any authored {@code Sounds} entry carries an offset of its own. */
    private static boolean hasOffsetSound(@Nullable Presentation.SoundCue[] sounds) {
        if (sounds == null) {
            return false;
        }
        for (Presentation.SoundCue cue : sounds) {
            if (cue != null && cue.effectiveDelayMs() > 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Parks a resolved cue until its delay elapses. Returns false when it could not be queued (the
     * world is unresolvable, or this world is already at {@link #MAX_PENDING_MOMENTS_PER_WORLD}), in
     * which case {@link #emitMoment} plays it immediately - a lost OFFSET, never a lost cue.
     */
    private boolean queueDelayedMoment(@Nonnull Store<EntityStore> store, @Nonnull StationSession s,
                                       @Nonnull String momentId, @Nonnull Presentation p,
                                       @Nonnull Vector3d targetPos, long delayMs) {
        World world;
        try {
            world = WorldEvictors.worldOf(store);
        } catch (Throwable t) {
            Log.fine("STATION could not resolve the world for a delayed moment: " + t.getMessage());
            return false;
        }
        ConcurrentLinkedQueue<PendingMoment> queue = pendingMomentsByWorld.queueFor(world);
        AtomicInteger count = pendingMomentCounts.computeIfAbsent(world, k -> new AtomicInteger());
        // Claim the slot FIRST and hand it back on refusal, so the ceiling holds exactly even if two
        // threads ever race here - reading then incrementing could admit both at the boundary.
        if (pendingMomentsAtCapacity(count.getAndIncrement())) {
            count.decrementAndGet();
            Log.fine("STATION delayed-moment queue is full for this world; playing '" + momentId + "' at once");
            return false;
        }
        // The position is COPIED, deliberately: the caller's Vector3d is a live mutable engine value
        // read a tick or more later, and a delayed cue should play where the moment happened, not
        // wherever the player has walked to by the time it fires.
        return queue.offer(new PendingMoment(s, momentId, p, new Vector3d(targetPos),
                scheduleCueAt(System.currentTimeMillis(), delayMs)));
    }

    /**
     * Parks the removal of {@code effectId} from {@code target} (the worker's double) until
     * {@code delayMs} elapses, on the same queue every delayed cue rides. Returns false when it
     * could not be queued (the world unresolvable, or the queue full), in which case the effect
     * stays on until the session's own teardown strips it: a lost expiry, never a stranded effect,
     * since every effect the engine puts on the double is tracked on the session.
     */
    private boolean queueEffectRemoval(@Nonnull Store<EntityStore> store, @Nonnull StationSession s,
                                       @Nonnull Ref<EntityStore> target, @Nonnull String effectId, long delayMs) {
        World world;
        try {
            world = WorldEvictors.worldOf(store);
        } catch (Throwable t) {
            Log.fine("STATION could not resolve the world for a timed puppet effect: " + t.getMessage());
            return false;
        }
        ConcurrentLinkedQueue<PendingMoment> queue = pendingMomentsByWorld.queueFor(world);
        AtomicInteger count = pendingMomentCounts.computeIfAbsent(world, k -> new AtomicInteger());
        if (pendingMomentsAtCapacity(count.getAndIncrement())) {
            count.decrementAndGet();
            Log.fine("STATION delayed-moment queue is full for this world; '" + effectId
                    + "' stays on the double until the session ends");
            return false;
        }
        return queue.offer(new PendingMoment(s, "Effect:" + effectId, null,
                new Vector3d(s.blockX + 0.5, s.blockY + 0.5, s.blockZ + 0.5),
                scheduleCueAt(System.currentTimeMillis(), delayMs), target, effectId));
    }

    /** Pure capacity gate for one world's delayed-cue queue. */
    static boolean pendingMomentsAtCapacity(int currentSize) {
        return currentSize >= MAX_PENDING_MOMENTS_PER_WORLD;
    }

    /**
     * Plays every cue in this world's delayed queue that has come due and leaves the rest parked.
     * Nothing is ever dropped for being late: a cue plays on the first tick at or after its own due
     * time, so two cues authored with different delays land in the order their delays put them -
     * with a resolution of one server tick. Two cues that come due inside the SAME tick both play in
     * that tick, in the order they were emitted; the delay orders cues across ticks, not within one.
     *
     * <p>Runs BEFORE the session loop in {@link #tickFrameOnce} and independently of it - a delayed
     * completion cue belongs to a session that has already stopped, and the world may by then hold
     * no sessions at all.
     *
     * <p>A cue whose player is gone (invalid ref) or has left this world is DISCARDED rather than
     * played: it is a positional cue for a body that is no longer there.
     */
    private void drainPendingMoments(@Nonnull World world, @Nonnull Store<EntityStore> store) {
        ConcurrentLinkedQueue<PendingMoment> queue = pendingMomentsByWorld.peek(world);
        if (queue == null || queue.isEmpty()) {
            return;
        }
        AtomicInteger count = pendingMomentCounts.get(world);
        long now = System.currentTimeMillis();
        Iterator<PendingMoment> it = queue.iterator();
        while (it.hasNext()) {
            PendingMoment pending = it.next();
            if (!cueDue(now, pending.dueAtMs())) {
                continue;
            }
            it.remove();
            if (count != null) {
                count.decrementAndGet();
            }
            StationSession s = pending.session();
            if (s.ref == null || !s.ref.isValid() || s.ref.getStore() != store) {
                continue;
            }
            try {
                if (pending.isEffectRemoval()) {
                    // The double's effect clock: the effect was put on with no expiry, so this
                    // is the only thing that ever takes it off before the session ends. A double
                    // already gone (the ref invalid) has nothing to take it off.
                    NativeEffectUtil.remove(store, pending.effectRef(), pending.effectId());
                } else if (pending.presentation() != null) {
                    playMoment(store, s, pending.presentation(), pending.targetPos());
                }
            } catch (Throwable t) {
                Log.fine("STATION delayed moment '" + pending.momentId() + "' failed: " + t.getMessage());
            }
        }
        // Self-heal: an emptied queue pins its counter back to zero, so no accounting slip can ever
        // accumulate into a world that reports itself permanently full.
        if (count != null && queue.isEmpty()) {
            count.set(0);
        }
    }

    /**
     * Whether a stop should discard whatever cues its session still has parked.
     *
     * <p>An INTERRUPT falls silent: a session that ended by walking off, taking a hit, dying, or
     * breaking its tool should not keep playing the sounds of work that is no longer happening. A
     * COMPLETION keeps them: the cues a finished run parked are the sound of work that DID happen,
     * and a non-looping ritual emits its final cycle's cues microseconds before stopping itself, so
     * sweeping by session alone would silence exactly the moment the ritual exists to celebrate.
     *
     * <p>The session's own COMPLETION cue is outside this either way: {@link #stop} emits it after
     * the sweep, into a queue that belongs to the WORLD rather than the session, so a completion
     * moment authoring a delay always plays.
     */
    static boolean dropsPendingCuesAtStop(@Nonnull StopReason reason) {
        return reason != StopReason.RITUAL_COMPLETE && reason != StopReason.INPUTS_EXHAUSTED;
    }

    /**
     * Discards every cue this session still has parked (see {@link #dropsPendingCuesAtStop} for
     * which stops reach here). Walks {@link #pendingMomentCounts} rather than the queue partition's
     * values because only the counter map exposes the world each queue belongs to, and its keys are
     * exactly the worlds that have ever parked a cue.
     */
    private void dropPendingMoments(@Nonnull StationSession s) {
        for (Map.Entry<World, AtomicInteger> entry : pendingMomentCounts.entrySet()) {
            ConcurrentLinkedQueue<PendingMoment> queue = pendingMomentsByWorld.peek(entry.getKey());
            if (queue == null) {
                continue;
            }
            int removed = 0;
            Iterator<PendingMoment> it = queue.iterator();
            while (it.hasNext()) {
                if (it.next().session() == s) {
                    it.remove();
                    removed++;
                }
            }
            if (removed > 0) {
                entry.getValue().addAndGet(-removed);
            }
        }
    }

    /**
     * Plays one already-resolved presentation: {@code Sounds} (in authored order),
     * {@code Particles}, {@code Shake}, and the two native-composition payloads. Reached either
     * inline from {@link #emitMoment} or, for a delayed cue, from {@link #drainPendingMoments}.
     *
     * <p><b>The presentation's {@code Target} is resolved HERE, at play time</b>
     * ({@link #resolveAim}), never at emit time: a delayed cue targeting the placed piece plays
     * where the piece IS when it comes due, and a piece consumed in between (a {@code Convert}
     * beat despawns its prop the same tick its cues fire) is answered by the socket's resting
     * position. At an entity target the sounds follow the entity, delivered to the players whose
     * tracker shows it, and a burst RIDES the entity only when its system provably ends on its own
     * (ziggfreed-common's {@link ParticleLifetimes}: an attached system has no playback cap, so it
     * lives until its own lifetime ends or its entity is removed); every other burst plays at the
     * entity's position under its {@code DurationSeconds} cap. {@link MomentBursts#plan} makes that
     * split, and rides nothing at the block or at a resting spot, so no burst ever rides the worker's
     * own body. An entity the tracker has shown nobody yet (spawned this tick) answers no viewers,
     * and the cue plays at its position instead.
     */
    private static void playMoment(@Nonnull Store<EntityStore> store, @Nonnull StationSession s,
                                   @Nonnull Presentation p, @Nonnull Vector3d targetPos) {
        Aim aim = resolveAim(store, s, p.getTarget(), targetPos);
        // Every Sounds entry reaching here plays NOW: an entry with its own offset was split off
        // into its own queued cue back in emitMoment, so this loop never re-reads a per-sound delay.
        Presentation.SoundCue[] sounds = p.getSounds();
        if (sounds != null) {
            for (Presentation.SoundCue cue : sounds) {
                if (cue == null || !cue.hasEventId()) {
                    continue;
                }
                if (aim.entity() == null
                        || Sound3D.playOn(cue.getEventId(), aim.entity(), 1f, 1f, store, "STATION", false) == 0) {
                    Sound3D.play(cue.getEventId(), aim.position(), store, "STATION");
                }
            }
        }
        // A system that ends on its own rides the entity; one that might never end plays at the
        // entity's position, where DurationSeconds caps it, so nothing endless ever rides.
        MomentBursts bursts = MomentBursts.plan(aim.source(), p.getParticles(),
                ParticleLifetimes::systemProvablyEnds);
        boolean attached = spawnAttachedParticles(store, aim, bursts.riding());
        spawnMomentParticles(store, s, burstArray(bursts.atPosition(attached)), aim.position());
        Presentation.Shake shake = p.getShake();
        if (shake != null && shake.getEffectId() != null && !shake.getEffectId().isBlank()) {
            float intensity = shake.getIntensity() != null ? shake.getIntensity().floatValue() : 1.0f;
            CameraShakeService.shake(s.playerRef, shake.getEffectId(), intensity);
        }
        // Native-composition payloads (seam wave decisions 51b/51d), fired on the player entity:
        // a Presentation.Interaction fires a native RootInteraction chain by id; a
        // Presentation.Effect applies a native EntityEffect by id (session-tracked so stop() removes
        // it). Both id-ref-only, both fail-closed (a missing id is a no-op, never a throw). The
        // EntityEffect apply is byte-parity-safe from this processing-locked frame - the shipped
        // hold effect already applies via the live store the same way (StationHoldController).
        // An effect applied by a cue that outlives its session (the completion moment, delayed or
        // not) is tracked on a session whose teardown has already run, so it lives out its own
        // EffectRef.DurationMs / the effect asset's TTL instead of being stripped at stop - the same
        // lifetime the undelayed completion cue has always had, since stop() strips tracked effects
        // before it plays that moment.
        if (s.ref != null && s.ref.isValid()) {
            Presentation.Interaction interaction = p.getInteraction();
            if (interaction != null && interaction.hasId()) {
                NativeChainFire.fire(store, s.ref, interaction.getId(), InteractionType.Use);
            }
            EffectRef effect = p.getEffect();
            if (effect != null && effect.hasId()) {
                applyMomentEffect(store, s, effect);
            }
        }
    }

    /** A burst list as the array the positional spawn takes; null when empty, which spawns nothing. */
    @Nullable
    private static Presentation.ModelParticle[] burstArray(@Nonnull List<Presentation.ModelParticle> bursts) {
        return bursts.isEmpty() ? null : bursts.toArray(new Presentation.ModelParticle[0]);
    }

    /**
     * A moment's {@code Effect}, on the target it names: the worker's own body (the default), or
     * the worker's double under {@code Target: "Puppet"} when one stands (the worker's own body
     * again when none does: the worker IS the performer then, {@link #effectGoesOnDouble}). On the
     * double the effect goes on with NO expiry, because the double carries no stat map and the
     * engine's effect timer never runs on it, and an authored {@code DurationMs} is kept by this
     * engine's own cue clock ({@link #queueEffectRemoval}); every effect either way is tracked on
     * the session, so the session's teardown strips whatever is still on.
     */
    private static void applyMomentEffect(@Nonnull Store<EntityStore> store, @Nonnull StationSession s,
                                          @Nonnull EffectRef effect) {
        Long durMs = effect.getDurationMs();
        boolean doubleStands = s.puppetActive && s.puppetRef != null && s.puppetRef.isValid();
        if (effectGoesOnDouble(effect, doubleStands)) {
            Ref<EntityStore> puppet = s.puppetRef;
            if (NativeEffectUtil.applyInfinite(store, puppet, effect.getId())) {
                s.appliedEffects.track(puppet, effect.getId());
                if (durMs != null && durMs > 0) {
                    getInstance().queueEffectRemoval(store, s, puppet, effect.getId(), durMs);
                }
            }
            return;
        }
        boolean applied = durMs != null && durMs > 0
                ? NativeEffectUtil.applyFor(store, s.ref, effect.getId(), durMs / 1000f, OverlapBehavior.OVERWRITE)
                : NativeEffectUtil.apply(store, s.ref, effect.getId());
        if (applied) {
            s.appliedEffects.track(s.ref, effect.getId());
        }
    }

    /**
     * PURE: does a moment's effect go on the worker's double? Only when it names the Puppet and a
     * double stands; otherwise the worker wears it, which is where a Player-targeted sting belongs
     * and where the work is performed when no double stands.
     */
    static boolean effectGoesOnDouble(@Nonnull EffectRef effect, boolean doubleStands) {
        return effect.targetsPuppet() && doubleStands;
    }

    // ==================== The presentation Target: block, display prop or double ====================

    /**
     * Where one moment plays: the entity its sounds follow and its bounded particles ride (null at
     * the block, or when no such entity stands), and the position every fallback plays at. The
     * {@code node} is the named model node an entity-attached burst rides, or null for the entity
     * itself.
     */
    private record Aim(@Nonnull AimSource source, @Nullable Ref<EntityStore> entity, @Nonnull Vector3d position,
            @Nullable String node) {
    }

    /**
     * Where a moment's sounds and particles play, as {@link #aimSource} decides it over what stands
     * right now. Never the worker's own body: a moment aimed at the performer with no double
     * standing plays at the block.
     */
    enum AimSource {
        /** The station block's centre. */
        BLOCK,
        /** The worked socket's live display prop. */
        DISPLAY_PROP,
        /** The worked socket's resting display position: its prop is gone (a Convert beat consumed the piece). */
        DISPLAY_RESTING,
        /** The worker's double. */
        DOUBLE
    }

    /**
     * PURE, the target decision: {@code Block} is the block; {@code Display} is the worked socket's
     * prop while it stands ({@code propStands}: a live handle whose position reads), else that
     * socket's resting display position, else the block when the action's sockets show no prop
     * ({@code socketShowsProp}); {@code Puppet} is the double while one stands, else the BLOCK. A
     * moment's sounds and particles never land on the real player, whose hidden body a burst
     * could otherwise ride until they log out; the effect has its own rule
     * ({@link #effectGoesOnDouble}).
     */
    @Nonnull
    static AimSource aimSource(@Nonnull Presentation.Target.Kind kind, boolean socketShowsProp, boolean propStands,
            boolean doubleStands) {
        return switch (kind) {
            case DISPLAY -> !socketShowsProp ? AimSource.BLOCK
                    : propStands ? AimSource.DISPLAY_PROP : AimSource.DISPLAY_RESTING;
            case PUPPET -> doubleStands ? AimSource.DOUBLE : AimSource.BLOCK;
            case BLOCK -> AimSource.BLOCK;
        };
    }

    /**
     * Resolves a presentation's {@code Target} for THIS session right now, through the pure
     * {@link #aimSource}: {@code Block} (or no target) is {@code blockPos}, where every moment has
     * always played; {@code Display} is the worked socket's prop ({@link #displaySocketIdFor}: the
     * ritual queue's current socket, else the first socket showing one) while it stands, else that
     * socket's resting display position ({@link #displayRestingPosition}), which is where a
     * {@code Convert} beat's cues land after the beat consumed the piece and dropped its prop;
     * {@code Puppet} is the worker's double while one stands, else the block. An entity whose
     * position cannot be read counts as not standing.
     */
    @Nonnull
    private static Aim resolveAim(@Nonnull Store<EntityStore> store, @Nonnull StationSession s,
                                  @Nullable Presentation.Target target, @Nonnull Vector3d blockPos) {
        Presentation.Target.Kind kind = target != null ? target.effectiveKind() : Presentation.Target.Kind.BLOCK;
        String node = target != null && target.hasNode() ? target.getNode() : null;
        try {
            String socketId = kind == Presentation.Target.Kind.DISPLAY ? displaySocketIdFor(s) : null;
            DisplayHandle prop = socketId != null ? getInstance().displayByBlock.get(
                    StationCustodyRetrieval.displayKey(s.blockKey, socketId)) : null;
            Vector3d propAt = prop != null ? entityPosition(store, prop.ref()) : null;
            Ref<EntityStore> performer = kind == Presentation.Target.Kind.PUPPET && s.puppetActive
                    && s.puppetRef != null && s.puppetRef.isValid() ? s.puppetRef : null;
            Vector3d performerAt = performer != null ? entityPosition(store, performer) : null;
            return switch (aimSource(kind, socketId != null, propAt != null, performerAt != null)) {
                case DISPLAY_PROP -> new Aim(AimSource.DISPLAY_PROP, prop.ref(), propAt, node);
                case DISPLAY_RESTING -> new Aim(AimSource.DISPLAY_RESTING, null,
                        displayRestingPosition(store, s, socketId, blockPos), null);
                case DOUBLE -> new Aim(AimSource.DOUBLE, performer, performerAt, node);
                case BLOCK -> new Aim(AimSource.BLOCK, null, blockPos, null);
            };
        } catch (Throwable t) {
            Log.fine("STATION could not resolve a moment target (" + kind + "): " + t.getMessage());
            return new Aim(AimSource.BLOCK, null, blockPos, null);
        }
    }

    /**
     * The socket a {@code Display}-targeted moment addresses: the ritual queue's current socket
     * ({@link StationSession#queueSocketId}), else the first Item socket of the running action that
     * authors a {@code Display} group; null when the action shows no prop at all.
     */
    @Nullable
    private static String displaySocketIdFor(@Nonnull StationSession s) {
        if (s.queueSocketId != null) {
            return s.queueSocketId;
        }
        Custody custody = runningActionCustody(s);
        if (custody == null) {
            return null;
        }
        for (Custody.ResolvedSocket socket : custody.effectiveSockets()) {
            if (socket.itemRoute() && socket.display() != null) {
                return socket.id();
            }
        }
        return null;
    }

    /** The running action's {@code Display} group for {@code socketId}, or null when that socket shows no prop. */
    @Nullable
    private static Custody.Display socketDisplayFor(@Nonnull StationSession s, @Nonnull String socketId) {
        Custody custody = runningActionCustody(s);
        if (custody == null) {
            return null;
        }
        for (Custody.ResolvedSocket socket : custody.effectiveSockets()) {
            if (socket.id().equalsIgnoreCase(socketId)) {
                return socket.display();
            }
        }
        return null;
    }

    /**
     * Where {@code socketId}'s prop last STOOD: the look this session last dressed it in through a
     * step's per-beat {@code Display} overlay ({@link StationSession#shownDisplays}, kept past the
     * prop's despawn), else the socket's own authored {@code Display}, placed off the block centre
     * facing-relative through the same pure core the spawn uses
     * ({@link StationCustodyDisplay#resolvePosition}). So a cue aimed at a piece that is already
     * gone lands exactly where the piece stood, lifted or not. {@code blockPos} when the socket
     * shows no prop.
     */
    @Nonnull
    private static Vector3d displayRestingPosition(@Nonnull Store<EntityStore> store, @Nonnull StationSession s,
                                                   @Nonnull String socketId, @Nonnull Vector3d blockPos) {
        double[] at = restingPosition(s.shownDisplays, socketId, () -> socketDisplayFor(s, socketId),
                s.blockX, s.blockY, s.blockZ, () -> momentBlockYaw(store, s));
        return at != null ? new Vector3d(at[0], at[1], at[2]) : blockPos;
    }

    /**
     * Remembers {@code look} as the display {@code socketId}'s prop was last dressed in, under the
     * one key {@link #restingDisplay} reads it back by (the socket id lowercased, whatever spelling
     * either side was handed).
     */
    static void rememberShownDisplay(@Nonnull Map<String, Custody.Display> shown, @Nonnull String socketId,
                                     @Nonnull Custody.Display look) {
        shown.put(socketId.toLowerCase(Locale.ROOT), look);
    }

    /**
     * PURE: the look {@code socketId}'s prop last stood in: the per-beat overlay this session last
     * dressed it in ({@link #rememberShownDisplay}), else the socket's own authored {@code Display}
     * (asked only when nothing is remembered), else null when the socket shows no prop.
     */
    @Nullable
    static Custody.Display restingDisplay(@Nonnull Map<String, Custody.Display> shown, @Nonnull String socketId,
                                          @Nonnull Supplier<Custody.Display> socketOwn) {
        Custody.Display remembered = shown.get(socketId.toLowerCase(Locale.ROOT));
        return remembered != null ? remembered : socketOwn.get();
    }

    /**
     * PURE: where {@code socketId}'s prop last stood, placed off the block centre facing-relative
     * through the same pure core the prop's spawn uses ({@link StationCustodyDisplay#resolvePosition})
     * under the look {@link #restingDisplay} settles; null when the socket shows no prop. The
     * block's facing yaw is read only when there is a look to place.
     */
    @Nullable
    static double[] restingPosition(@Nonnull Map<String, Custody.Display> shown, @Nonnull String socketId,
                                    @Nonnull Supplier<Custody.Display> socketOwn, int blockX, int blockY, int blockZ,
                                    @Nonnull DoubleSupplier blockYaw) {
        Custody.Display display = restingDisplay(shown, socketId, socketOwn);
        return display != null
                ? StationCustodyDisplay.resolvePosition(display, blockX, blockY, blockZ, blockYaw.getAsDouble())
                : null;
    }

    /** An entity's current position as a fresh vector, or null when it cannot be read (gone, no transform). */
    @Nullable
    private static Vector3d entityPosition(@Nonnull Store<EntityStore> store, @Nullable Ref<EntityStore> ref) {
        if (ref == null || !ref.isValid()) {
            return null;
        }
        try {
            TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
            return transform != null ? new Vector3d(transform.getPosition()) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * The entity-attached particle route: every burst rides {@code aim.entity()} (or its named
     * node), delivered to the players whose tracker shows that entity through the shared
     * primitive. The caller hands in only bursts whose system ends on its own
     * (ziggfreed-common's {@link ParticleLifetimes}), since an attached system has no playback cap:
     * it lives until its own lifetime ends or its entity is removed (a prop when its piece is
     * consumed or taken back, a double when the session ends), and {@code DurationSeconds} cannot
     * shorten it. Answers false when nothing was delivered (no bursts, a fresh entity nobody has been
     * shown yet, nobody near, an entity with no network id), so the caller plays the same bursts at
     * the aim's position instead and no cue is lost. The authored {@code PositionOffset} rides as the entity-local
     * offset and {@code RotationOffset} as the entity-local rotation, both as the engine's own
     * attached-particle leaf takes them.
     */
    private static boolean spawnAttachedParticles(@Nonnull Store<EntityStore> store, @Nonnull Aim aim,
                                                  @Nonnull List<Presentation.ModelParticle> particles) {
        if (particles.isEmpty() || aim.entity() == null) {
            return false;
        }
        List<ModelParticleService.AttachedParticle> attached = new ArrayList<>(particles.size());
        for (Presentation.ModelParticle burst : particles) {
            if (burst == null || !burst.hasSystemId()) {
                continue;
            }
            Vec3 offset = burst.getPositionOffset();
            Rotation rot = burst.getRotationOffset();
            attached.add(ModelParticleService.AttachedParticle.of(burst.getSystemId())
                    .withScale((float) burst.effectiveScale())
                    .withColor(ModelParticleService.tint(burst.getColor()))
                    .at(aim.node() != null ? EntityPart.Entity : EntityPart.Self, aim.node())
                    .withOffsets(offset == null ? null : new Vector3f(
                                    offset.getX() != null ? offset.getX().floatValue() : 0f,
                                    offset.getY() != null ? offset.getY().floatValue() : 0f,
                                    offset.getZ() != null ? offset.getZ().floatValue() : 0f),
                            rot == null ? null : new Direction(
                                    (float) rot.effectiveYawDegrees(), (float) rot.effectivePitchDegrees(),
                                    (float) rot.effectiveRollDegrees())));
        }
        return !attached.isEmpty() && ModelParticleService.spawnOn(store, aim.entity(), attached) > 0;
    }

    /**
     * Plays every authored {@code Presentation.Particles} burst at {@code targetPos}, in authored
     * order: each entry contributes its own {@code Scale}, {@code DurationSeconds} playback cap,
     * {@code RotationOffset} (degrees, converted to the engine's radian yaw/pitch/roll arguments),
     * and FACING-RELATIVE {@code PositionOffset} (composed through the one shared
     * {@link StationBlockFacing} reader, exactly like {@code Custody.Display.Offset} and
     * {@code Puppet.Offset}). An entry authoring only {@code SystemId} reproduces the pre-array
     * single-string behavior byte for byte (scale 1, a 4s cap, zero rotation, no offset).
     *
     * <p>Every burst goes through {@code ziggfreed-common}'s full-arity
     * {@code ModelParticleService.spawnAt} (rotation, scale, the {@code Color} tint and the
     * playback cap together, the one engine overload that carries both a colour and a cap), so a
     * tinted burst keeps its leak guard. The per-burst duration cap is load-bearing: at least one
     * shipped particle asset ({@code Block_Gem_Sparks}) authors an unbounded spawner that never
     * stops without it.
     */
    private static void spawnMomentParticles(@Nonnull Store<EntityStore> store, @Nonnull StationSession s,
            @Nullable Presentation.ModelParticle[] particles, @Nonnull Vector3d targetPos) {
        spawnPresentationParticles(store, particles, targetPos, () -> momentBlockYaw(store, s));
    }

    /**
     * The session-free core of {@link #spawnMomentParticles}, shared with
     * {@code StationStructures}' pattern-moment playback so the per-burst duration-cap LEAK GUARD
     * and the facing-relative offset composition live in exactly one place. {@code blockYaw}
     * supplies the facing yaw LAZILY - it is resolved only when some burst actually authors a
     * {@code PositionOffset}, keeping the no-offset path free of the world read.
     */
    static void spawnPresentationParticles(@Nonnull Store<EntityStore> store,
            @Nullable Presentation.ModelParticle[] particles, @Nonnull Vector3d targetPos,
            @Nonnull java.util.function.DoubleSupplier blockYaw) {
        if (particles == null || particles.length == 0) {
            return;
        }
        double resolvedYaw = Double.NaN;
        for (Presentation.ModelParticle burst : particles) {
            if (burst == null || !burst.hasSystemId()) {
                continue;
            }
            Vector3d pos = targetPos;
            Vec3 offset = burst.getPositionOffset();
            if (offset != null) {
                if (Double.isNaN(resolvedYaw)) {
                    resolvedYaw = blockYaw.getAsDouble();
                }
                double[] world = StationBlockFacing.rotateOffset(
                        offset.getX() != null ? offset.getX() : 0.0,
                        offset.getY() != null ? offset.getY() : 0.0,
                        offset.getZ() != null ? offset.getZ() : 0.0,
                        resolvedYaw);
                pos = new Vector3d(targetPos.x() + world[0], targetPos.y() + world[1], targetPos.z() + world[2]);
            }
            Rotation rot = burst.getRotationOffset();
            float yaw = rot != null && rot.getYaw() != null ? (float) Math.toRadians(rot.getYaw()) : 0f;
            float pitch = rot != null && rot.getPitch() != null ? (float) Math.toRadians(rot.getPitch()) : 0f;
            float roll = rot != null && rot.getRoll() != null ? (float) Math.toRadians(rot.getRoll()) : 0f;
            if (!ModelParticleService.spawnAt(store, burst.getSystemId(), pos, yaw, pitch, roll,
                    (float) burst.effectiveScale(), ModelParticleService.tint(burst.getColor()),
                    burst.effectiveDurationSeconds())) {
                Log.fine("STATION moment particle '" + burst.getSystemId() + "' did not spawn");
            }
        }
    }

    /**
     * The placed station block's own facing yaw for a moment's facing-relative particle offset,
     * try-guarded to {@code 0.0} (an unresolvable world degrades to world-space placement, never
     * aborts the burst) - the same fail-soft contract {@link StationBlockFacing} itself keeps.
     */
    private static double momentBlockYaw(@Nonnull Store<EntityStore> store, @Nonnull StationSession s) {
        try {
            return StationBlockFacing.yawRadians(WorldEvictors.worldOf(store), s.blockX, s.blockY, s.blockZ);
        } catch (Throwable t) {
            Log.fine("STATION could not resolve the world for a moment particle offset: " + t.getMessage());
            return 0.0;
        }
    }

    /**
     * The station's EFFECTIVE {@code flairId -> momentId -> Presentation} map (design 9.6's
     * open vocabulary, {@link FlairCatalog#effectiveFlairsFor}), or {@code null} when the
     * station itself is gone (a mid-session catalog re-fold has dropped it entirely).
     */
    @Nullable
    private static Map<String, Map<String, Presentation>> effectiveFlairs(@Nonnull StationSession s) {
        StationAsset asset = StationCatalog.getInstance().getStation(s.stationId);
        if (asset == null) {
            return null;
        }
        return FlairCatalog.getInstance().effectiveFlairsFor(s.stationId, asset);
    }

    /**
     * The per-swing beat: re-fires the work animation as a ONE-SHOT and emits the TWO moments a
     * swing owns at the block - {@link StationFlairs#MOMENT_SWING} (the swing itself) and
     * {@link StationFlairs#MOMENT_IMPACT} (the strike landing behind it). The clip re-fire routes by
     * {@link StationSession#seatMode}.
     *
     * <p>Both moments emit UNCONDITIONALLY and resolve their own base through
     * {@link #emitMoment}: an action that authors neither entry costs one null map lookup per swing
     * and plays nothing, while a flair that authors one WITHOUT a base entry still gets to play -
     * which a "only emit when the action authored it" gate would have silently forbidden. What makes
     * the impact cue late is its own {@code Presentation.DelayMs}, riding the same one queue every
     * other delayed cue rides.
     */
    private void runSwing(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
                          @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        if (StationCatalog.getInstance().getStation(s.stationId) == null) {
            return;
        }
        Player swingPlayer = store.getComponent(s.ref, Player.getComponentType());
        if (s.puppetActive) {
            // Puppet presentation (design 4.3): supersedes useActionSlotForSwing entirely - the
            // puppet has no sit pose to fight, so it always plays its natural Emote-slot clip
            // (its own default, or the currently-suspended step's Puppet.Clip override) and syncs
            // its held prop, instead of routing anything onto the (now possibly hidden) real
            // player. Round-8: the CLIP re-fire is suppressed for a stepped program whose steps
            // author their own Puppet.Clip (s.stepProgramAuthorsClip - those clips fire at each
            // step's iteration entry); the prop sync still runs regardless.
            StationPuppetController.playSwing(s, store, commandBuffer, swingPlayer, !s.stepProgramAuthorsClip);
        } else if (useActionSlotForSwing(s.seatMode)) {
            StationHoldController.playActionSwing(s, swingPlayer, store);
        } else {
            StationHoldController.playEmote(s, store);
        }
        Vector3d blockPos = new Vector3d(s.blockX + 0.5, s.blockY + 0.5, s.blockZ + 0.5);
        emitMoment(store, s, StationFlairs.MOMENT_SWING, null, blockPos);
        emitMoment(store, s, StationFlairs.MOMENT_IMPACT, null, blockPos);

        if (s.durabilityPerSwing > 0 && !s.idleMode && swingPlayer != null) {
            drainHeldToolDurability(store, s.ref, swingPlayer, wearAmount(s.durabilityPerSwing, s.wearScale));
        }
    }

    /** The pure seat-vs-effect swing-route decision. */
    static boolean useActionSlotForSwing(boolean seatMode) {
        return seatMode;
    }

    /**
     * The ONE pure due-time scheduler in this engine: the millisecond at which a cue delayed by
     * {@code delayMs} comes due. EVERY offset cue resolves through it - a moment's own
     * {@code Presentation.DelayMs}, a single {@code Sounds} entry's, and the {@code Impact} moment
     * that is late purely because it authors one - so there is deliberately no second scheduling
     * rule to keep in step with this one.
     */
    static long scheduleCueAt(long nowMs, long delayMs) {
        return nowMs + delayMs;
    }

    /**
     * The matching pure due check: true once {@code nowMs} has reached a scheduled
     * {@code dueAtMs}. A non-positive {@code dueAtMs} means "nothing scheduled" (the swing-impact
     * slot's own empty value), so it is never due.
     */
    static boolean cueDue(long nowMs, long dueAtMs) {
        return dueAtMs > 0 && nowMs >= dueAtMs;
    }


    /**
     * Every native {@code GatherType} the active hotbar item has a tool spec for, mapped to that
     * spec's power - backs the ADDRESSED {@code hytale:tool_power} read
     * ({@code {"Factor":"hytale:tool_power","Param":"<GatherType>"}}). Pre-resolved into the
     * {@code FactorContext} rather than read live at resolve time, so the pre-session
     * {@code Requires} gate (which builds a context with no live {@code Store}) still answers
     * correctly instead of degrading to 0. Try-guarded like its sibling reads.
     *
     * <p>The fold itself is the shared {@code entity.HeldItemUtil.toolPowersOf}, so a gather type a
     * tool authors TWICE keeps the STRONGEST spec here exactly as it does everywhere else that
     * reads a tool's powers.
     */
    @Nonnull
    private static Map<String, Double> resolveHeldToolPowers(@Nonnull Player player) {
        try {
            ItemStack held = PlayerAccess.activeHotbarItem(player);
            Item item = held != null ? held.getItem() : null;
            ItemTool itemTool = item != null ? item.getTool() : null;
            return HeldItemUtil.toolPowersOf(itemTool != null ? itemTool.getSpecs() : null);
        } catch (Throwable t) {
            Log.fine("STATION could not resolve the held tool's gather powers: " + t.getMessage());
            return Map.of();
        }
    }

    /** Adapts live {@code ItemToolSpec}s to the pure {@code StationToolScaling.ToolPower} shape. */
    @Nonnull
    private static List<StationToolScaling.ToolPower> toolPowers(@Nullable ItemToolSpec[] specs) {
        if (specs == null || specs.length == 0) {
            return List.of();
        }
        List<StationToolScaling.ToolPower> out = new ArrayList<>(specs.length);
        for (ItemToolSpec spec : specs) {
            if (spec != null) {
                out.add(new StationToolScaling.ToolPower(spec.getGatherType(), spec.getPower()));
            }
        }
        return out;
    }

    // ==================== STOPPING ====================

    /**
     * The pure gate for the session-completion presentation moment: fires only for a
     * NON-SILENT stop with at least one completed cycle.
     */
    static boolean shouldPlayCompletion(boolean silent, int cyclesDone) {
        return !silent && cyclesDone >= 1;
    }

    /**
     * The session-completion presentation moment itself: plays the SESSION's own action's
     * {@code Moments.Completion} through the SAME {@link #emitMoment} choke point, on the
     * {@link StationFlairs#MOMENT_COMPLETION} moment id. Plays at the PLAYER's position, not the
     * block (completion celebrates the player).
     */
    private static void playCompletionMoment(@Nonnull StationSession s, @Nonnull Store<EntityStore> store) {
        TransformComponent transform = store.getComponent(s.ref, TransformComponent.getComponentType());
        if (transform == null) {
            return;
        }
        Vector3d playerPos = transform.getPosition();
        // No base is passed: emitMoment resolves the session's own snapshotted "Completion" entry,
        // the same route every other action-authored moment takes.
        emitMoment(store, s, StationFlairs.MOMENT_COMPLETION, null, playerPos);
    }

    /**
     * The one idempotent exit funnel. Each teardown step is individually guarded so one
     * failure never skips the rest. {@code store} is null on paths where the entity is gone.
     *
     * <p><b>R4 companion fix, extended (round-6 puppet smoke, D-A secondary)</b>: {@code
     * commandBuffer} is nullable - most call sites (the frame-tick drain, {@code toggle}'s
     * re-press exit, and now {@link #onDamage}/{@link #stopForRef} - both DAMAGED and DIED thread
     * the live {@code CommandBuffer} their own dispatch already receives) hold one, so both the
     * custody display-prop despawn AND the puppet {@code Scale} reveal apply on those paths
     * instead of being silently skipped (a damage-interrupt/death used to strand a still-connected
     * player invisible with no recovery until their next {@code PlayerReadyEvent}). Only the
     * shutdown/disconnect sweeps ({@link #stopFor}/{@link #stopAll}) genuinely have no live
     * accessor and still pass {@code null} - {@link #returnCustody} falls back cleanly there (the
     * custody display prop, if any, is left behind - it is {@code NonSerialized} so it never
     * survives a restart regardless), and the puppet reveal correctly relies on the production
     * {@code PlayerReadyEvent} safety net ({@link StationPuppetController#reassertOnReady}) for
     * those two paths, since a disconnecting/shutting-down player has no live entity left to
     * network a reveal packet to anyway.
     */
    private void stop(@Nonnull StationSession s, @Nonnull StopReason reason,
                      @Nullable Store<EntityStore> store, @Nullable CommandBuffer<EntityStore> commandBuffer) {
        if (!s.stopped.compareAndSet(false, true)) {
            return;
        }
        // This run's held HUD rows (the session row, its item rows, its lucky-find rows) are its own
        // ledger for the whole run and never fade on a clock while it is live - they go away TOGETHER,
        // right here, whichever of the many reasons below ended it (this is the one funnel every stop
        // path reaches, silent ones included).
        fadeSessionRows(s.playerRef);
        // A session whose work came to its end tells its worker so (the shared WorkNotice's Done).
        StationNotices.ended(s, reason, store, commandBuffer);
        // Work.Carry: remember where this run's count stood, for a session the worker starts here soon after.
        rememberCount(s);
        byPlayer.remove(s.playerUuid, s);
        // And the grants bound to working here stop counting now (with no store, a disconnect, the entity is gone).
        if (store != null && s.ref != null) {
            StationWork.workChanged(store, s.ref);
        }
        if (s.blockKey != null) {
            byBlock.remove(s.blockKey, s.playerUuid);
        }
        // Selection wave (decision 56): the chosen output category is session-scoped - clear it on
        // every stop path so it can never bleed into a future session (the session object is
        // discarded anyway; this is the explicit "cleared at stop" guarantee).
        s.chosenOutputCategory = null;
        // An INTERRUPTED session's still-parked cues go with it: work has stopped, so its leftover
        // sounds should not arrive afterwards. A COMPLETION keeps them - the cues of a run that
        // finished are the sound of work that happened. The COMPLETION cue itself is emitted below,
        // after this point, into the world-scoped queue, so a delayed completion moment survives the
        // stop either way.
        if (dropsPendingCuesAtStop(reason)) {
            dropPendingMoments(s);
        }

        // Placed-input custody hand-back: every exit path whose player is still PRESENT in the
        // world (re-press, walk-off, damage, death, tool-changed, out-of-inputs, inventory-full,
        // session-cap, feature-disabled, step-failed) funnels through this ONE call before any of
        // the notification logic below runs. A DISCONNECT, a SERVER STOP and a WORLD CHANGE leave
        // standing placed custody IN the world stash instead (custodyReturnsAtStop) - the stash is
        // chunk-persisted, so the player collects it on return ("leave the stew on and log off");
        // the in-flight iteration's refund still runs on every path.
        // Multi-station teardown, BEFORE the primary custody return: refund the in-flight
        // iteration's consumed inputs (mutually exclusive with a custody return per M1 - a
        // Produce.To:Custody already cleared the ledger), then release every remote anchor's
        // occupancy claim (returning its custody only on the hand-back reasons). The primary
        // block's own custody returns just below.
        boolean returnsCustody = custodyReturnsAtStop(reason);
        refundIterationLedger(s, commandBuffer);
        releaseAnchorClaims(s, commandBuffer, returnsCustody);

        if (returnsCustody) {
            StationAsset stopAsset = StationCatalog.getInstance().getStation(s.stationId);
            Custody stopCustody = stopAsset != null && s.actionId != null
                    ? ActionResolver.resolve(stopAsset, s.actionId).getCustody() : null;
            returnCustody(s, stopCustody, commandBuffer);
        }

        // Actively-working block state (Custody.States.Working): work has stopped by definition, so
        // darken whatever block this session left burning/running. Unconditional and idempotent,
        // the same posture as returnCustody above and revealAndDespawn below - this ONE call covers
        // EVERY stop reason (RITUAL_COMPLETE, INPUTS_EXHAUSTED, ANCHOR_LOST, PATH_BLOCKED,
        // STEP_FAILED, TOOL_CHANGED, damage, death, disconnect, shutdown, ...) with no per-reason
        // hook, because a failing step program reaches here through dispatchProgram's Failed branch.
        // Deliberately AFTER releaseAnchorClaims + returnCustody: on a hand-back stop both have
        // already handed the claims back, so the Loaded-vs-Empty read below sees the post-return
        // truth and a remote anchor darkens all the way to Empty instead of stranding a Loaded
        // look over nothing; on a leave-it stop the standing stash keeps the block Loaded, which
        // is the honest look for materials still in the world.
        exitWorkingState(s);

        // Puppet reveal + despawn (round-4 design, doc section 4.4): the SAME unconditional-on-
        // every-exit-path posture as returnCustody above, threading the SAME nullable
        // commandBuffer (accessor-bug fix, fix round: the mutation itself must go through the
        // tick-safe commandBuffer, never a live store, from a processing context like toggle/the
        // heartbeat) - see StationPuppetController#revealAndDespawn for the full contract.
        StationPuppetController.revealAndDespawn(s, commandBuffer);

        // Native EntityEffect teardown (seam wave decision 51d): strip every session-applied
        // Presentation.Effect on EVERY exit path, mirroring returnCustody/revealAndDespawn's
        // unconditional posture. removeAll is fail-closed per entry (a gone ref/effect no-ops), and
        // clears the tracked list unconditionally. Prefer the live store when the entity is still
        // resolvable (byte-parity with releaseHold's own store-routed removeEffect); else the
        // tick-safe commandBuffer; else leave it (a disconnected/dead player's effects clear on
        // relog/respawn anyway - the same tradeoff the null-commandBuffer puppet/anchor paths accept).
        if (!s.appliedEffects.isEmpty()) {
            if (store != null) {
                s.appliedEffects.removeAll(store);
            } else if (commandBuffer != null) {
                s.appliedEffects.removeAll(commandBuffer);
            }
        }

        boolean entityAlive = store != null && s.ref != null && s.ref.isValid() && s.ref.getStore() == store;
        boolean silent = reason == StopReason.DISCONNECTED || reason == StopReason.SERVER_STOP
                || reason == StopReason.DIED || reason == StopReason.WORLD_CHANGED;

        if (entityAlive) {
            StationHoldController.stopEmote(s, store);
        }
        if (reason != StopReason.SERVER_STOP) {
            StationHoldController.resetCamera(s.playerRef);
        }
        if (entityAlive) {
            StationHoldController.releaseHold(s, store);
        }
        if ((s.seatMode || s.entityMountMode) && entityAlive) {
            // Same removal call for BOTH Mount surfaces - it just clears MountedComponent,
            // agnostic of Block vs Entity controller type.
            StationMountController.dismount(s.ref, store);
        }
        if (s.entityMountMode) {
            // TICK-SAFETY FIX (R4-pattern, see StationEntityMountController's header javadoc): a
            // direct store.removeEntity throws "Store is currently processing!" from inside an
            // interaction-handler/tick context (every real call site here) - despawn takes the
            // tick-safe commandBuffer instead. When commandBuffer is null (the shutdown/
            // disconnect/damage/death sweeps), the anchor is left behind - harmless, it is
            // NonSerialized so it cannot survive a restart regardless, the SAME documented
            // tradeoff returnCustody's own display-prop despawn already accepts.
            StationEntityMountController.despawn(s.mountAnchorRef, commandBuffer);
        }
        if (!silent && s.playerRef != null) {
            try {
                String reasonKey = stopReasonKey(reason);
                if (reasonKey != null) {
                    toast(s.playerRef, RpgMsg.tr(reasonKey));
                }
                // The Completion-trigger loot pass runs BEFORE the summary so anything it grants
                // still lands in the item ledger the summary renders (design section 4.5.1).
                if (entityAlive && s.cyclesDone >= 1) {
                    rollCompletionLoot(s, store, commandBuffer);
                }
                if (s.cyclesDone > 0) {
                    // Summary enrichers (design section 7.2/7.3) run INSIDE this call, before the
                    // unconditional StationSessionCompletedEvent fires below.
                    showSessionSummary(s, store, reason);
                }
                if (entityAlive && shouldPlayCompletion(silent, s.cyclesDone)) {
                    playCompletionMoment(s, store);
                }
            } catch (Throwable t) {
                Log.fine("STATION stop notification failed: " + t.getMessage());
            }
        }
        // The ONE unconditional cleanup signal (design section 3.1/7.3): fires for EVERY stop,
        // silent included, AFTER the non-silent summary (enrichers included) + completion moment
        // above - a listener always sees its enricher state before this clears it session-side.
        StationEvents.fireSessionCompleted(store, s.playerRef, s.playerUuid, s.sessionId, s.stationId,
                reason.name(), silent, s.cyclesDone, System.currentTimeMillis() - s.startedAtMs);
        Log.fine("STATION session ended (" + reason + ") for " + s.playerUuid
                + " at " + s.stationId + " after " + s.cyclesDone + " cycle(s)");
    }

    /**
     * PURE: does a stop for this reason hand standing placed custody back to the player? A
     * DISCONNECT, a SERVER STOP and a WORLD CHANGE leave the stash in the world instead - custody
     * is chunk-persisted, so material a player walked away from is still theirs to collect at the
     * block later, and those three paths are exactly the ones that can run without the owning
     * world's thread (so they must not touch chunk state either way). Every other reason's player
     * is still present in the world, and the hand-back keeps its long-standing behavior.
     */
    static boolean custodyReturnsAtStop(@Nonnull StopReason reason) {
        return reason != StopReason.DISCONNECTED && reason != StopReason.SERVER_STOP
                && reason != StopReason.WORLD_CHANGED;
    }

    // ==================== External exit hooks ====================

    /**
     * Damage interrupt (from {@code StationInterruptDamageSystem}, Inspect group, read-only).
     *
     * <p><b>Puppet-reveal fix (round-6 puppet smoke, D-A secondary):</b> {@code commandBuffer} is
     * the SAME live one {@code StationInterruptDamageSystem#handle} already receives from its
     * {@code DamageEventSystem} dispatch - threading it through here (instead of the prior
     * always-{@code null}) lets {@link #stop}'s puppet reveal
     * ({@link StationPuppetController#revealAndDespawn}) actually apply the {@code Scale} un-hide
     * on this exit path, rather than being skipped entirely (a damage-interrupt left a hidden
     * player stuck invisible for the rest of the connected session with no recovery until the next
     * {@code PlayerReadyEvent} - a very common way to end a work session). A placed-input custody
     * display prop despawn still routes through the same {@code commandBuffer}.
     */
    public void onDamage(@Nonnull Ref<EntityStore> victimRef, @Nonnull Store<EntityStore> store,
            @Nullable CommandBuffer<EntityStore> commandBuffer) {
        StationSession s = sessionOf(victimRef, store);
        if (s != null && s.interruptOnDamage) {
            stop(s, StopReason.DAMAGED, store, commandBuffer);
        }
    }

    /**
     * The live session belonging to the entity {@code ref} points at, or {@code null} when it has
     * none. ONE map lookup: {@link #byPlayer} is already keyed by player uuid, and the victim's own
     * {@code PlayerRef} component carries that uuid - the damage/death hooks used to linear-scan
     * every live session purely because they held a {@code Ref} instead of a uuid, an un-indexed
     * product of (damage-or-death events per second) x (live sessions) that grew with both axes at
     * once.
     *
     * <p>The identity re-check ({@code getStore()}/{@code getIndex()}) preserves the pre-lookup
     * semantic exactly: only the session's OWN entity counts, so a stale ref left by a respawn or a
     * relog never resolves. Never throws.
     */
    @Nullable
    private StationSession sessionOf(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        if (byPlayer.isEmpty()) {
            return null;
        }
        PlayerRef playerRef;
        try {
            playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        } catch (Throwable t) {
            Log.fine("STATION session lookup failed: " + t.getMessage());
            return null;
        }
        UUID uuid = playerRef != null ? playerRef.getUuid() : null;
        if (uuid == null) {
            return null;
        }
        StationSession s = byPlayer.get(uuid);
        if (s == null || s.ref == null || s.ref.getStore() != store || s.ref.getIndex() != ref.getIndex()) {
            return null;
        }
        return s;
    }

    /**
     * What the entity {@code ref} points at is working at now, or {@code null} when it runs no
     * live session: CommonLib's "working at a station" answer ({@link StationWork}, filled at
     * setup), which its {@code ZigWorkingAt} condition asks every tick for each holder of a grant
     * bound to a station. The station is its {@code Stations/} file's name ({@code Sawmill}), the
     * cycle the one being worked (the completed count plus one, the index a cycle's own rolls read
     * as {@code rpgstations:cycle_count}), and the piece the session's factor item, the same stack
     * the {@code hytale:item_*} factors read, so a knob and a roll agree. The empty-map fast path,
     * then one component read and one map lookup, with {@link #sessionOf}'s identity re-check
     * against the ref's own store, so a stale ref never resolves. Never throws.
     */
    @Nullable
    public StationWork.Work workOf(@Nonnull ComponentAccessor<EntityStore> accessor,
            @Nonnull Ref<EntityStore> ref) {
        if (byPlayer.isEmpty()) {
            return null;
        }
        try {
            PlayerRef playerRef = accessor.getComponent(ref, PlayerRef.getComponentType());
            UUID uuid = playerRef != null ? playerRef.getUuid() : null;
            StationSession s = uuid != null ? byPlayer.get(uuid) : null;
            if (s == null || s.stopped.get() || s.ref == null || s.stationId == null
                    || s.ref.getStore() != ref.getStore() || s.ref.getIndex() != ref.getIndex()) {
                return null;
            }
            return new StationWork.Work(s.stationId, s.cyclesDone + 1 + s.carriedCycles, s.factorItem);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Death hook - camera reset fires before the respawn screen.
     *
     * <p><b>Puppet-reveal fix (round-6 puppet smoke, D-A secondary):</b> {@code commandBuffer} is
     * the SAME live one {@code StationDeathSystem#onComponentAdded} already receives - see
     * {@link #onDamage}'s javadoc for the identical rationale (death is connected, so no
     * {@code PlayerReadyEvent} follows to trigger the safety net either).
     */
    public void stopForRef(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                           @Nonnull StopReason reason, @Nullable CommandBuffer<EntityStore> commandBuffer) {
        StationSession s = sessionOf(ref, store);
        if (s != null) {
            stop(s, reason, store, commandBuffer);
        }
    }

    /** Disconnect hook; no store, entity is gone. */
    public void stopFor(@Nonnull UUID playerUuid, @Nonnull StopReason reason) {
        StationPageOpener.forget(playerUuid);
        StationSession s = byPlayer.get(playerUuid);
        if (s != null) {
            stop(s, reason, null, null);
        }
    }

    /**
     * Server shutdown: best-effort teardown of every live session, then a drop of every volatile
     * block-keyed entry no session was behind (occupancy, the display side map, the discovered
     * -block index, pending picker choices).
     *
     * <p>Placed custody itself is NOT touched here: the stash lives on the block's chunk section
     * and is saved with it, so material a player left in a station is exactly what they find after
     * the restart. The display props are {@code NonSerialized}, so they cannot outlive the process
     * and are respawned from the stash on the block's first touch of the next boot. Touching a
     * dying world's entity store from the shutdown thread would risk a throw for something no
     * player can observe.
     */
    public void stopAll(@Nonnull StopReason reason) {
        for (StationSession s : new ArrayList<>(byPlayer.values())) {
            stop(s, reason, null, null);
        }
        int dropped = forgetBlockKeyedState(key -> true);
        if (dropped > 0) {
            Log.fine("STATION shutdown dropped " + dropped + " volatile display handle(s)");
        }
    }

    // ==================== Owner ceilings (Settings.Limits) ====================

    /**
     * The owner's authored per-world ceilings, or {@code null} when none were authored. Read live
     * (never cached) so a settings reload takes effect on the next press, exactly like the engine
     * master switch beside it.
     */
    @Nullable
    private static RpgStationsSettingsAsset.Limits limits() {
        return SettingsCatalog.getInstance().current().getLimits();
    }

    /** True when {@code world} already runs as many sessions as the owner allows. */
    private boolean atSessionCap(@Nonnull World world) {
        RpgStationsSettingsAsset.Limits l = limits();
        return l != null && RpgStationsSettingsAsset.Limits.atCapacity(l.getMaxSessionsPerWorld(),
                () -> countLiveSessions(world, s -> true));
    }

    /** True when {@code world} already carries as many live worker doubles as the owner allows. */
    private boolean atPuppetCap(@Nonnull World world) {
        RpgStationsSettingsAsset.Limits l = limits();
        return l != null && RpgStationsSettingsAsset.Limits.atCapacity(l.getMaxPuppetsPerWorld(),
                () -> countLiveSessions(world, s -> s.puppetActive));
    }

    /**
     * True when the chunk section holding {@code (x,y,z)} already carries as many stashes as the
     * owner allows ({@code Limits.MaxStashesPerSection}). Enforced only where a NEW stash would be
     * created - topping up an existing one never counts.
     */
    private boolean atStashCap(@Nonnull World world, int x, int y, int z) {
        RpgStationsSettingsAsset.Limits l = limits();
        return l != null && RpgStationsSettingsAsset.Limits.atCapacity(l.getMaxStashesPerSection(),
                () -> countStashesInSection(world, x, y, z));
    }

    /**
     * How many NOT-yet-stopped sessions in {@code world} satisfy {@code match}. Counts the world's
     * own session queue rather than the global player map, so the answer is per-world by
     * construction; a stopped session still awaiting its frame drain is excluded, so the count
     * tracks what is genuinely live rather than what has not been swept yet.
     */
    private int countLiveSessions(@Nonnull World world, @Nonnull Predicate<StationSession> match) {
        ConcurrentLinkedQueue<StationSession> queued = sessionsByWorld.peek(world);
        if (queued == null) {
            return 0;
        }
        int live = 0;
        for (StationSession s : queued) {
            if (!s.stopped.get() && match.test(s)) {
                live++;
            }
        }
        return live;
    }

    /** How many blocks in the chunk section holding {@code (x,y,z)} carry a stash (0 when the section is unloaded). */
    private static int countStashesInSection(@Nonnull World world, int x, int y, int z) {
        try {
            ChunkStore chunkStore = world.getChunkStore();
            Ref<ChunkStore> sectionRef = chunkStore.getChunkSectionReferenceAtBlock(x, y, z);
            if (sectionRef == null || !sectionRef.isValid()) {
                return 0;
            }
            return BlockStashes.countInSection(chunkStore.getStore(), sectionRef);
        } catch (Throwable t) {
            Log.fine("STATION stash count failed at (" + x + ", " + y + ", " + z + "): " + t.getMessage());
            return 0;
        }
    }

    // ==================== World unload / disconnect eviction ====================

    /**
     * World-unload teardown, driven by {@code RpgStationsPlugin}'s own {@code RemoveWorldEvent}
     * listener: stop every session still running in {@code world}, then forget every VOLATILE
     * block-keyed entry that named it (occupancy, display handles, the discovered-block index,
     * pending picker choices).
     *
     * <p>Every one of this engine's block-keyed maps is GLOBAL and keyed by a composite
     * {@code "<worldUuid>:<x>:<y>:<z>"} string rather than partitioned per world, so the world-uuid
     * prefix the key already carries is the whole sweep; without it a fleet that creates and
     * destroys instance worlds would accumulate entries (and pinned display entity refs) for the
     * whole uptime.
     *
     * <p>Eviction drops ONLY volatile state. It never reads, returns or clears a stash: placed
     * custody lives on the world's own chunks, unloads with them, and comes back with them - and a
     * world DELETED outright takes its stashes with its chunk files, exactly like chests.
     *
     * <p>Runs BEFORE the shared {@code WorldEvictors} fan-out at the call site, deliberately: that
     * fan-out drops the per-world session queue this method reads. Never throws.
     */
    public void onWorldRemoved(@Nonnull World world) {
        try {
            ConcurrentLinkedQueue<StationSession> queued = sessionsByWorld.peek(world);
            if (queued != null) {
                for (StationSession s : new ArrayList<>(queued)) {
                    try {
                        stop(s, StopReason.WORLD_CHANGED, null, null);
                    } catch (Throwable t) {
                        Log.warn("STATION world-unload session stop failed: " + t.getMessage());
                    }
                }
            }
            String worldUuid = worldUuidTextOf(world);
            if (worldUuid == null) {
                return;
            }
            String prefix = StationAnchors.worldPrefix(worldUuid);
            // Belt and braces: a session whose world queue entry was already drained is still in
            // byPlayer, and its block key names this world. stop() is idempotent, so a session
            // reached twice costs nothing.
            for (StationSession s : new ArrayList<>(byPlayer.values())) {
                if (s.blockKey != null && s.blockKey.startsWith(prefix)) {
                    try {
                        stop(s, StopReason.WORLD_CHANGED, null, null);
                    } catch (Throwable t) {
                        Log.warn("STATION world-unload session stop failed: " + t.getMessage());
                    }
                }
            }
            int forgotten = forgetBlockKeyedState(key -> key.startsWith(prefix));
            if (forgotten > 0) {
                Log.fine("STATION world unload dropped " + forgotten + " volatile display handle(s) in world "
                        + world.getName());
            }
        } catch (Throwable t) {
            Log.warn("STATION world-unload teardown failed: " + t.getMessage(), t);
        }
    }

    /**
     * Drops every VOLATILE entry whose block key {@code keyMatches} - the display side map, the
     * occupancy map, the discovered-block index, and any pending picker choice made at such a
     * block - and returns how many DISPLAY HANDLES went with it (the count worth logging; the rest
     * are pure index entries). Placed custody itself is untouched: it lives on the chunks, not in
     * these maps.
     *
     * <p>{@code stationBlockItemToId} is deliberately NOT swept: it maps a block ITEM id to a station
     * id, is derived from the loaded assets, and is the same in every world, so a world unload has
     * nothing to say about it.
     *
     * <p>Pure bookkeeping: no entity, world, or block write happens here, because both callers are
     * teardown paths where the owning world is already going away.
     */
    private int forgetBlockKeyedState(@Nonnull Predicate<String> keyMatches) {
        int handles = 0;
        for (String key : new ArrayList<>(displayByBlock.keySet())) {
            if (keyMatches.test(key) && displayByBlock.remove(key) != null) {
                handles++;
            }
        }
        byBlock.keySet().removeIf(keyMatches);
        knownStationBlocks.keySet().removeIf(keyMatches);
        pendingByPlayer.values().removeIf(p -> keyMatches.test(p.blockKey()));
        // The unattended index's block keys AND hydrated-section markers carry the same world-uuid
        // prefix, so the one predicate sweeps both (the stashes themselves ride the chunks).
        unattendedIndex.dropMatching(keyMatches);
        // The linked-pile lines told once are keyed "<player>|<block key>".
        linkWaitTold.removeIf(key -> keyMatches.test(key.substring(key.indexOf('|') + 1)));
        linkFullTold.removeIf(key -> keyMatches.test(key.substring(key.indexOf('|') + 1)));
        return handles;
    }

    /** {@code world}'s own uuid as the text a block key carries, or {@code null} when unreadable. */
    @Nullable
    private static String worldUuidTextOf(@Nonnull World world) {
        UUID uuid = worldUuidOf(world);
        return uuid != null ? uuid.toString() : null;
    }

    /** {@code world}'s uuid, or null when its config cannot be read. Never throws. */
    @Nullable
    private static UUID worldUuidOf(@Nonnull World world) {
        try {
            return world.getWorldConfig().getUuid();
        } catch (Throwable t) {
            Log.fine("STATION could not read a world uuid: " + t.getMessage());
            return null;
        }
    }

    /**
     * The puppet presentation route's {@code PlayerReadyEvent} safety net (design section 4.4,
     * leg P5): see {@link StationPuppetController#reassertOnReady} for the full contract.
     * Deliberately NOT gated on any remembered session - a restart wipes every in-memory {@link
     * StationSession} by construction, so this runs unconditionally on every ready.
     */
    public void reassertPuppetOnReady(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        StationPuppetController.reassertOnReady(ref, store);
    }

    /**
     * Boot-time performer orphan reconcile (seam wave decision 48/55): despawn EVERY performer
     * double in {@code store} (the boot policy - no in-memory {@link StationSession} survives a
     * restart, so a persistent performer whose owning session died with the server would otherwise
     * strand forever). Wired ONCE per world at first {@code PlayerReadyEvent} by
     * {@code RpgStationsPlugin}; a transient ({@code NonSerialized}) performer is already gone at
     * boot, so this is the load-bearing sweep for a persistent performer. Inert (empty summary,
     * never throws) when {@code PerformerIdentityComponent} is not registered.
     */
    public void reconcilePerformersAtBoot(@Nonnull Store<EntityStore> store) {
        try {
            PerformerReconciler.ReconcileSummary summary =
                    PerformerReconciler.sweep(store, PerformerReconciler.bootDespawnAll());
            if (summary.despawned() > 0) {
                Log.info("STATION performer boot reconcile: despawned " + summary.despawned()
                        + " orphan performer(s) of " + summary.scanned() + " scanned");
            }
        } catch (Throwable t) {
            Log.warn("STATION performer boot reconcile failed: " + t.getMessage());
        }
    }

    /**
     * Engage-time performer orphan reconcile: despawn a stale double left AT {@code blockKey} by a
     * prior crashed session whose owner is not {@code engagingOwner}. Deferred one tick via
     * {@code world.execute} so the native performer sweep ({@code forEachEntityParallel}) runs
     * OUTSIDE {@code toggle()}'s write-processing lock; the freshly spawned own double (owned by the
     * engaging player) is KEPT by {@code engageStale}. Inert when the identity component is not
     * registered or no orphan exists.
     */
    private void reconcileStalePerformersAtEngage(@Nullable World world, @Nonnull Store<EntityStore> store,
            @Nonnull UUID engagingOwner, @Nonnull String blockKey) {
        if (world == null) {
            return;
        }
        try {
            world.execute(() -> {
                try {
                    PerformerReconciler.sweep(store, PerformerReconciler.engageStale(engagingOwner, blockKey));
                } catch (Throwable t) {
                    Log.warn("STATION performer engage reconcile failed: " + t.getMessage());
                }
            });
        } catch (Throwable t) {
            Log.warn("STATION performer engage reconcile dispatch failed: " + t.getMessage());
        }
    }

    // ==================== Convert transaction core ====================

    enum ConversionState { RUNNABLE, NO_INPUTS, NO_ROOM }

    /**
     * One resolved conversion attempt. {@link #inputs}/{@link #outputs} are the chosen conversion's
     * FULL native-shaped arrays, so a multi-input recipe drives the {@code Convert} phase's one
     * atomic consume/produce pair rather than needing a step split; {@link #conversion} is the
     * row itself (its essence-only mark says whether an empty output is the route's own shape).
     */
    static final class ConversionCheck {
        final ConversionState state;
        @Nullable final Ingredient[] inputs;
        @Nullable final Ingredient[] outputs;
        /** The chosen row (null for a non-runnable check). */
        @Nullable final StationAsset.Conversion conversion;
        /**
         * The action's {@code Recipe}, carried through so the produce phase reads its {@code Yield};
         * null for a non-runnable check or a Steps program (which has no recipe at all).
         */
        @Nullable StationAsset.Recipe recipe;
        /**
         * The chosen conversion's effective per-cycle pace override in ms (seam wave decision 52's
         * {@code Conversion.DurationMs}, incl. a baked {@code FromCrafting.NativeTime} transform), or
         * {@code <= 0} when this conversion authors none - the engine then falls to {@code
         * Work.CycleMs}. Meaningful only for a {@code RUNNABLE} check.
         */
        final long durationMs;

        /** The non-runnable shape: no chosen conversion at all. */
        ConversionCheck(ConversionState state) {
            this(state, null, 0L);
        }

        /** The runnable shape: the chosen row's own input and output arrays ride the check. */
        ConversionCheck(ConversionState state, @Nullable StationAsset.Conversion conversion, long durationMs) {
            this.state = state;
            this.conversion = conversion;
            this.inputs = conversion != null ? conversion.getInput() : null;
            this.outputs = conversion != null ? conversion.getOutput() : null;
            this.durationMs = durationMs;
        }

        /** Fluent: attach the action's recipe to a RUNNABLE check. */
        @Nonnull
        ConversionCheck withRecipe(@Nullable StationAsset.Recipe recipe) {
            this.recipe = recipe;
            return this;
        }
    }

    /**
     * The CONVERSION selection for one cycle: narrow the action's ONE {@code Recipe} to the chosen
     * output category (the picker's choice, else the recipe's own first-authored default) and return
     * the first conversion whose inputs are available, carrying the recipe on the returned check so
     * the produce phase reads its {@code Yield}.
     *
     * <p>There is no tool arm here: the ACTION's {@code Tool} is the one gate, already checked at
     * engage and re-checked every heartbeat. Two transforms behind two different tools are two
     * ACTIONS, and the ordered {@code Actions} list picks between them.
     */
    @Nonnull
    private ConversionCheck selectConversion(@Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, @Nonnull Player player,
            @Nullable StationCustodyClaim claim, boolean fromCustody, @Nullable String chosenCategory) {
        return selectConversion(asset, action, player, claim, fromCustody, chosenCategory, null);
    }

    /**
     * As above, addressing {@code socketOverride} (the ritual queue's current socket) as the pile
     * every input without a {@code Socket} of its own draws from; null keeps the classic
     * first-Item-socket addressing.
     *
     * <p><b>The fallback routes ride here too.</b> When no authored or derived row runs from
     * custody and the recipe authors {@code Fallback}, the piece in the addressed socket is
     * offered ONE row, the first route that applies to it ({@link StationFallbackRoutes#routeFor}:
     * the crafting share, else essence only), built for THAT piece and put through the same
     * runnable check as any row. Offering one row is what keeps a full inventory honest: a share
     * row with no room answers NO_ROOM, and the essence-only row, whose empty output always fits,
     * never stands behind it to run instead. A row scan that found a covering row but no room
     * never falls back either: a full inventory is a full inventory, and a fallback must never
     * quietly destroy a piece a covering row would have paid for.
     */
    @Nonnull
    ConversionCheck selectConversion(@Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, @Nonnull Player player,
            @Nullable StationCustodyClaim claim, boolean fromCustody, @Nullable String chosenCategory,
            @Nullable String socketOverride) {
        return selectConversion(asset, action, player, claim, fromCustody, chosenCategory, socketOverride, null);
    }

    /**
     * As above, asking {@code worker} (the worker's factor readings, null where nobody is asked) the two
     * per-worker fallback leaves: a route whose {@code PreferWhen} passes is offered BEFORE the authored and derived
     * rows (still one row, still put through the runnable check, so a preferred share with no room answers
     * NO_ROOM rather than reaching for anything else), and the crafting share is multiplied by its {@code Ladder}
     * wherever that route is offered. A preferred route that does not apply to the piece leaves the usual order.
     */
    @Nonnull
    ConversionCheck selectConversion(@Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, @Nonnull Player player,
            @Nullable StationCustodyClaim claim, boolean fromCustody, @Nullable String chosenCategory,
            @Nullable String socketOverride, @Nullable FactorLookup worker) {
        StationAsset.Recipe recipe = action.getRecipe();
        if (recipe == null) {
            return new ConversionCheck(ConversionState.NO_INPUTS);
        }
        Custody custody = action.getCustody();
        List<Custody.ResolvedSocket> sockets = custody != null ? custody.effectiveSockets() : List.of();
        StationAsset.Fallback fallback = recipe.getFallback();
        double shareScale = craftingShareScale(fallback, worker);
        if (fromCustody && fallback != null && claim != null && worker != null) {
            boolean preferShare = fallback.getCraftingShare() != null
                    && StationGates.passes(fallback.getCraftingShare().getPreferWhen(), worker);
            boolean preferEssence = fallback.getEssenceOnly() != null
                    && StationGates.passes(fallback.getEssenceOnly().getPreferWhen(), worker);
            if (preferShare || preferEssence) {
                StationAsset.Conversion[] preferred = fallbackRowsFor(fallback, claim, sockets, socketOverride,
                        shareScale, true, preferShare, preferEssence);
                if (preferred.length > 0) {
                    ConversionCheck first = firstRunnableConversionFromCustody(claim, player, preferred, sockets,
                            socketOverride);
                    if (first.state != ConversionState.NO_INPUTS) {
                        return first.state == ConversionState.RUNNABLE ? first.withRecipe(recipe) : first;
                    }
                }
            }
        }
        StationAsset.Conversion[] conversions = StationCatalog.getInstance()
                .resolvedConversions(asset, action.getActionId(), recipe);
        conversions = conversionsForCategory(conversions,
                effectiveCategory(chosenCategory, recipe.getFromCrafting(), conversions));
        // The runnable scan walks candidates by effective Tier ascending, STABLE inside a tier - a
        // file authoring no Tier anywhere scans in pure authored order exactly as before, and
        // derived rows (stamped tier 1) yield to unauthored tier-0 hand-written rows.
        conversions = tierOrdered(conversions);
        ConversionCheck check = fromCustody
                ? firstRunnableConversionFromCustody(claim, player, conversions, sockets, socketOverride)
                : firstRunnableConversion(player, conversions);
        if (check.state == ConversionState.NO_INPUTS && fromCustody && fallback != null
                && claim != null) {
            // The scan is handed EXACTLY the rows the fallback offers, at most one
            // (StationFallbackRoutes#offeredRows), so a share row with no room answers NO_ROOM.
            StationAsset.Conversion[] offered = fallbackRowsFor(fallback, claim, sockets, socketOverride,
                    shareScale, false, false, false);
            if (offered.length > 0) {
                check = firstRunnableConversionFromCustody(claim, player, offered, sockets, socketOverride);
            }
        }
        return check.state == ConversionState.RUNNABLE ? check.withRecipe(recipe) : check;
    }

    /** The worker's reading of the crafting share's {@code Ladder}; 1 with no ladder, no route or nobody asked. */
    private static double craftingShareScale(@Nullable StationAsset.Fallback fallback, @Nullable FactorLookup worker) {
        StationAsset.Fallback.CraftingShare share = fallback != null ? fallback.getCraftingShare() : null;
        if (share == null || share.getLadder() == null || worker == null) {
            return ContributionScale.NEUTRAL_SCALE;
        }
        return ContributionScaling.multiplier(share.getLadder(), worker::resolve);
    }

    /** True when the recipe's fallback carries a per-worker leaf, so a selection is worth handing a worker lookup. */
    private static boolean fallbackAsksWorker(@Nullable StationAsset.Recipe recipe) {
        StationAsset.Fallback fallback = recipe != null ? recipe.getFallback() : null;
        if (fallback == null) {
            return false;
        }
        StationAsset.Fallback.CraftingShare share = fallback.getCraftingShare();
        StationAsset.Fallback.EssenceOnly essence = fallback.getEssenceOnly();
        return (share != null && (share.getPreferWhen() != null || share.getLadder() != null))
                || (essence != null && essence.getPreferWhen() != null);
    }

    /**
     * The conversion an authored {@code Convert} beat runs: the SAME selection the classic loop
     * makes before dispatch (custody-sourced when the action authors Custody, narrowed to the
     * session's chosen output category, addressed to the ritual queue's current socket), made at
     * the beat because an authored program chose nothing before it started.
     */
    @Nonnull
    ConversionCheck selectConversionForStep(@Nonnull StationStepContext ctx, @Nonnull StationStep step) {
        StationSession s = ctx.session;
        Custody custody = ctx.action.getCustody();
        StationCustodyClaim claim = custody != null
                ? custodyClaimForAnchor(s, step.getAt()) : null;
        return selectConversion(ctx.asset, ctx.action, ctx.player, claim, custody != null,
                s.chosenOutputCategory, s.queueSocketId, ctx.snapshot);
    }

    /**
     * How many times a Convert beat runs its matched row this cycle ({@link StationBatch}): the beat's or the
     * recipe's {@code Batch} read of the worker, held to what the row's inputs can feed from where the beat draws
     * (the addressed custody pile, else the worker's bag) and to the room the outputs need in the worker's bag, and
     * never below the one the selection already found runnable. 1 with no batch authored, so a beat with none
     * runs exactly as before.
     */
    int batchRuns(@Nonnull StationStepContext ctx, @Nonnull StationStep step, @Nonnull ConversionCheck check,
            @Nonnull Ingredient[] yieldedOutputs, boolean fromCustody) {
        int batch = StationBatch.resolve(StationBatch.batchOf(step.getConvert(), check.recipe), ctx.snapshot);
        if (fromCustody && ctx.action.getCustody() != null && check.inputs != null && check.inputs.length > 0) {
            // A heaped socket converts every piece it holds in one beat (Work.Heap): the heap's pieces are the batch's floor.
            StationCustodyClaim heapClaim = custodyClaimForAnchor(ctx.session, step.getAt());
            if (heapClaim != null) {
                String heapSocket = StationCustody.socketIdFor(check.inputs[0].getSocket(), ctx.session.queueSocketId,
                        ctx.action.getCustody().effectiveSockets());
                batch = StationCustodyHeap.batchWithHeap(batch, heapClaim.heapPieces(heapSocket));
            }
        }
        ctx.session.cycleBatch = Math.max(1, batch);
        if (batch <= 1 || check.inputs == null) {
            return 1;
        }
        int feed;
        if (fromCustody && ctx.action.getCustody() != null) {
            StationSession s = ctx.session;
            StationCustodyClaim claim = custodyClaimForAnchor(s, step.getAt());
            List<Custody.ResolvedSocket> sockets = ctx.action.getCustody().effectiveSockets();
            feed = feedableCycles(check.inputs, in -> StationCustody.availableInPile(
                    claim != null ? claim.items(StationCustody.socketIdFor(in.getSocket(), s.queueSocketId, sockets))
                            : null,
                    liveIngredientMatcher(in)));
        } else {
            feed = feedableCyclesFromInventory(check.inputs, PlayerAccess.combinedBackpackStorageHotbar(ctx.player));
        }
        int runs = StationBatch.count(batch, feed);
        while (runs > 1 && !InventoryGrant.canAddAll(ctx.player, stacksOf(StationBatch.times(yieldedOutputs, runs)))) {
            runs--;
        }
        return runs;
    }

    /** {@code outputs} as {@link ItemStack}s, for the one all-outputs-fit room check (a null or id-less entry skipped). */
    @Nonnull
    private static List<ItemStack> stacksOf(@Nonnull Ingredient[] outputs) {
        List<ItemStack> stacks = new ArrayList<>(outputs.length);
        for (Ingredient out : outputs) {
            if (out != null && out.getItemId() != null && !out.getItemId().isBlank()) {
                stacks.add(new ItemStack(out.getItemId(), out.effectiveQuantity()));
            }
        }
        return stacks;
    }

    /**
     * The fallback rows for the piece in the addressed socket ({@code socketOverride}, else the
     * first Item socket), the live adapter over {@link StationFallbackRoutes#offeredRows}: at most
     * ONE row, the first route that applies to the OLDEST item still counted in that pile that
     * passes the gear filter, and none when the metadata guard refuses the pile's real unique stack
     * (a count pile with no unique stack passes it, since it carries no metadata at all). Empty
     * when nothing there falls back. The filter's {@code Quality} route reads the real stack's own
     * quality for the piece it is, and its item's for a counted entry ({@link #pileEntryQualityOf}).
     */
    @Nonnull
    private static StationAsset.Conversion[] fallbackRowsFor(@Nonnull StationAsset.Fallback fallback,
            @Nonnull StationCustodyClaim claim, @Nonnull List<Custody.ResolvedSocket> sockets,
            @Nullable String socketOverride, double shareScale, boolean preferredOnly, boolean preferShare,
            boolean preferEssence) {
        String socketId = StationCustody.socketIdFor(null, socketOverride, sockets);
        ItemStack unique = claim.uniqueStack(socketId);
        if (unique != null && !StationMetadataGuard.accepts(unique)) {
            return new StationAsset.Conversion[0];
        }
        return StationFallbackRoutes.offeredRows(fallback, claim.items(socketId),
                itemId -> StationFallbackRoutes.inFilter(fallback, itemId, liveResourceTypeIdsOf(itemId),
                        liveRawTagsOf(itemId), liveFunctionOf(itemId), pileEntryQualityOf(unique, itemId)),
                itemId -> RecipeIndex.live().catalog().craftingRecipeOf(itemId),
                shareScale, preferredOnly, preferShare, preferEssence);
    }

    /**
     * Does a placed material with no covering row fall back at all? What placement acceptance asks
     * beside the conversion rows: the gear filter, the metadata guard over the real held stack, and
     * at least one route applying to the piece (a crafting share its own recipe leaves a line for,
     * or the essence-only route being on). Custody-routed only, since both routes read a placed
     * stack.
     */
    static boolean fallbackAccepts(@Nullable StationAsset.Fallback fallback, @Nullable ItemStack held,
            @Nullable String heldItemId, @Nullable String[] heldResourceTypeIds,
            @Nullable Map<String, String[]> heldTags, @Nullable String heldFunction, @Nullable String heldQuality) {
        if (fallback == null || heldItemId == null || heldItemId.isBlank()) {
            return false;
        }
        if (!StationFallbackRoutes.inFilter(fallback, heldItemId, heldResourceTypeIds, heldTags, heldFunction,
                heldQuality)) {
            return false;
        }
        if (!StationMetadataGuard.accepts(held)) {
            return false;
        }
        return StationFallbackRoutes.anyRouteApplies(fallback, heldItemId,
                RecipeIndex.live().catalog().craftingRecipeOf(heldItemId));
    }

    /**
     * PURE (the {@code Conversion.Tier} knob): the candidate rows re-ordered by effective tier
     * ascending, STABLE so authored order decides inside a tier. Returns the SAME array when
     * nothing would move (every effective tier equal), so the no-Tier-anywhere file costs one scan
     * and keeps its byte-identical order. Null rows sort at tier 0 and are skipped downstream.
     */
    @Nullable
    static StationAsset.Conversion[] tierOrdered(@Nullable StationAsset.Conversion[] conversions) {
        if (conversions == null || conversions.length < 2) {
            return conversions;
        }
        boolean anyDiffer = false;
        int first = effectiveTierOf(conversions[0]);
        for (int i = 1; i < conversions.length; i++) {
            if (effectiveTierOf(conversions[i]) != first) {
                anyDiffer = true;
                break;
            }
        }
        if (!anyDiffer) {
            return conversions;
        }
        StationAsset.Conversion[] ordered = conversions.clone();
        Arrays.sort(ordered, Comparator.comparingInt(StationService::effectiveTierOf));
        return ordered;
    }

    /** PURE: a row's effective tier (null row = 0, matching the unauthored reader-default). */
    private static int effectiveTierOf(@Nullable StationAsset.Conversion c) {
        return c != null ? c.effectiveTier() : 0;
    }

    /**
     * Every conversion the action's own {@code Recipe} resolves to, in derived order. Used by the
     * reads that ask "what can this action make/accept at all" rather than "what runs this cycle" -
     * the sneak+F picker's category strip and custody's derived acceptance matcher.
     */
    @Nonnull
    private static StationAsset.Conversion[] allConversionsFor(@Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action) {
        StationAsset.Recipe recipe = action.getRecipe();
        if (recipe == null) {
            return new StationAsset.Conversion[0];
        }
        StationAsset.Conversion[] one = StationCatalog.getInstance()
                .resolvedConversions(asset, action.getActionId(), recipe);
        return one != null ? one : new StationAsset.Conversion[0];
    }

    // ==================== Multi-output selection (selection wave, decision 50/56) ====================

    /** The sneak+F routing outcome (pure decision core, {@link #decideRoute}). */
    enum Route {
        /** No selection surface applies: run the classic engage (plain F, or a single-category station). */
        TOGGLE,
        /** Open the multi-output picker page (2+ derived output categories). */
        PICKER
    }

    /**
     * PURE (decision 50/56, re-scoped by decision 65; widened by decision 96): the sneak+F routing
     * decision. A non-sneak press always {@link Route#TOGGLE}s (plain F engages work). A sneak
     * press opens the {@link Route#PICKER} when the station derives 2+ distinct output categories
     * OR the resolved action carries 2+ AUTHORED conversions (set recipes make conversion choice
     * player-visible; the derived rows keep the category rule, so 33 derived species never explode
     * into 33 rows), else {@link Route#TOGGLE}. Unit-tested across every combination.
     *
     * <p><b>Decision 65 (maintainer ruling, 2026-07-29) retired the native-bench route</b> that
     * decision 51a had put ahead of the picker here: a station block authoring a native
     * {@code BlockType.Bench} identity used to open the vanilla crafting/processing WINDOW on
     * sneak+F instead of anything of ours. The cooking fire was its only user and the maintainer
     * ruled the native window off it, so the whole branch (this enum's {@code BENCH} constant, the
     * {@code StationBenchWindow} opener, and the block's own {@code Bench}/{@code BlockEntity}
     * authoring) is gone rather than left dormant. Sneak+F is picker-or-toggle everywhere now.
     */
    @Nonnull
    static Route decideRoute(boolean sneaking, int distinctCategoryCount, int authoredConversionCount) {
        if (!sneaking) {
            return Route.TOGGLE;
        }
        return distinctCategoryCount > 1 || authoredConversionCount >= 2 ? Route.PICKER : Route.TOGGLE;
    }

    /** The picker row-key namespace for one AUTHORED conversion (a category id never carries a colon-prefixed reserved word). */
    static final String CONVERSION_ROW_PREFIX = "conversion:";

    /** PURE: the picker row key addressing the authored conversion at {@code resolvedIndex}. */
    @Nonnull
    static String conversionRowKey(int resolvedIndex) {
        return CONVERSION_ROW_PREFIX + resolvedIndex;
    }

    /**
     * PURE: the resolved-array index a picker row key addresses, or {@code -1} for a plain
     * category id (or a malformed key). The inverse of {@link #conversionRowKey}.
     */
    static int parseConversionRowIndex(@Nullable String chosen) {
        if (chosen == null || !chosen.regionMatches(true, 0, CONVERSION_ROW_PREFIX, 0,
                CONVERSION_ROW_PREFIX.length())) {
            return -1;
        }
        try {
            return Integer.parseInt(chosen.substring(CONVERSION_ROW_PREFIX.length()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * PURE (decision 56, widened by decision 96): the conversions a session with the given chosen
     * selection may run. {@code chosenCategory} null/blank returns the input array UNCHANGED (the
     * byte-identical all-categories behavior every station has today); a set category returns only
     * the conversions whose {@code Category} matches it (case-insensitive); an authored-row key
     * ({@link #conversionRowKey}) returns exactly that one row. A null input array returns null. An
     * untagged conversion (null {@code Category}) is EXCLUDED once a category is chosen - a chosen
     * output never silently falls back to an untagged conversion. An authored-row key whose index
     * no longer resolves (content refolded between pick and press) falls back to the unfiltered
     * array rather than blanking the station.
     */
    @Nullable
    static StationAsset.Conversion[] conversionsForCategory(@Nullable StationAsset.Conversion[] all,
            @Nullable String chosenCategory) {
        if (all == null || chosenCategory == null || chosenCategory.isBlank()) {
            return all;
        }
        int rowIndex = parseConversionRowIndex(chosenCategory);
        if (rowIndex >= 0) {
            return rowIndex < all.length && all[rowIndex] != null
                    ? new StationAsset.Conversion[] {all[rowIndex]}
                    : all;
        }
        List<StationAsset.Conversion> kept = new ArrayList<>(all.length);
        for (StationAsset.Conversion c : all) {
            if (c != null && c.getCategory() != null && chosenCategory.equalsIgnoreCase(c.getCategory())) {
                kept.add(c);
            }
        }
        return kept.toArray(new StationAsset.Conversion[0]);
    }

    /**
     * PURE (decision 57): the EFFECTIVE output-category filter a session runs with, given the
     * player's explicit choice (if any), the resolved action's {@code FromCrafting} spec, and the
     * derived conversions. An explicit picker choice ({@code chosenCategory} non-blank) ALWAYS wins
     * verbatim. With NO explicit choice, a MULTI-category station (its derived conversions span
     * &gt;1 distinct source category) defaults to its FIRST AUTHORED priority - the first
     * {@code FromCrafting.Categories} entry that actually produced a derived conversion (the array
     * order IS the default priority; authors control the plain-F default by ordering), falling back
     * to the first derived conversion's own category when {@code FromCrafting} is absent (a purely
     * hand-authored multi-category station). A single-category or fully-untagged station returns
     * {@code null} - the byte-identical all-pass, so {@link #conversionsForCategory} leaves the
     * array untouched exactly as the pre-selection engine did (the null-with-one-category case).
     */
    @Nullable
    static String effectiveCategory(@Nullable String chosenCategory,
            @Nullable StationAsset.FromCrafting fromCrafting,
            @Nullable StationAsset.Conversion[] conversions) {
        if (chosenCategory != null && !chosenCategory.isBlank()) {
            return chosenCategory;
        }
        List<String> distinct = distinctConversionCategories(conversions);
        if (distinct.size() <= 1) {
            return null;
        }
        // Multi-category, no explicit choice: the first authored FromCrafting category that is
        // actually present in the derived set is the default (a first-authored category that
        // derived nothing must not blank out the station, so skip to the next present one).
        if (fromCrafting != null && fromCrafting.getCategories() != null) {
            for (String authored : fromCrafting.getCategories()) {
                if (authored == null || authored.isBlank()) {
                    continue;
                }
                for (String present : distinct) {
                    if (present.equalsIgnoreCase(authored)) {
                        return present;
                    }
                }
            }
        }
        return distinct.get(0);
    }

    /**
     * PURE (decision 56): the ORDERED, case-insensitively-distinct list of source-category tags
     * across {@code conversions} (untagged conversions contribute nothing). First-seen order is
     * preserved so the picker's tab strip is deterministic. Empty when nothing is tagged (a
     * single-category or fully-untagged station - no picker), size &gt; 1 gates the picker.
     */
    @Nonnull
    static List<String> distinctConversionCategories(@Nullable StationAsset.Conversion[] conversions) {
        List<String> out = new ArrayList<>();
        if (conversions == null) {
            return out;
        }
        for (StationAsset.Conversion c : conversions) {
            if (c == null || c.getCategory() == null || c.getCategory().isBlank()) {
                continue;
            }
            String cat = c.getCategory();
            boolean seen = false;
            for (String existing : out) {
                if (existing.equalsIgnoreCase(cat)) {
                    seen = true;
                    break;
                }
            }
            if (!seen) {
                out.add(cat);
            }
        }
        return out;
    }

    /**
     * PURE (decision 56, picker cost/name wave): the representative CONVERSION for a category -
     * the FIRST conversion in order whose {@code Category} matches and whose output resolves a
     * usable item id. Null when no tagged conversion for that category has a resolvable output
     * item id. {@link #representativeOutputFor} and {@link #pickerCostLine} both derive from this
     * SAME scan so a picker tab's icon/name and its cost line always describe ONE conversion, never
     * two independently-chosen ones.
     *
     * <p>The no-preference overload - equivalent to passing a null preferred input below, i.e. the
     * plain first-match every caller had before decision 66.
     */
    @Nullable
    static StationAsset.Conversion representativeConversionFor(@Nullable StationAsset.Conversion[] conversions,
            @Nonnull String category) {
        return representativeConversionFor(conversions, category, null, null);
    }

    /**
     * PURE (decision 66, maintainer smoke fix 2026-07-29): the representative CONVERSION for a
     * category, BIASED to the material the station actually has in front of it.
     *
     * <p>The sawmill derives one conversion per log SPECIES per category (33 in all - 11 species x
     * Planks/Decorative/Ornate), and {@code StationRecipeDeriver} sorts them by output item id, so
     * the plain first-match above always answered {@code Wood_Blackwood_*} no matter what was
     * loaded: a sawmill packed with oak logs previewed three Blackwood tabs. This overload scans
     * the same category in the same order but RETURNS the first conversion whose INPUT matches
     * {@code preferredInputItemId} (exactly, or through its {@code ResourceTypeId} family via
     * {@code preferredInputResourceTypeIds}), falling back to the first usable conversion when the
     * preferred item matches nothing in this category - so a category the loaded material cannot
     * actually produce still renders a meaningful tab instead of vanishing.
     *
     * <p>A null/blank preferred item is the byte-identical pre-decision-66 behavior. The engine's
     * own output is unaffected either way: which conversion actually RUNS is
     * {@link #firstRunnableConversionFromCustody}'s job against the live claim, and it already
     * picked the loaded species correctly - this bias only fixes what the picker DISPLAYS.
     */
    @Nullable
    static StationAsset.Conversion representativeConversionFor(@Nullable StationAsset.Conversion[] conversions,
            @Nonnull String category, @Nullable String preferredInputItemId,
            @Nullable String[] preferredInputResourceTypeIds) {
        if (conversions == null) {
            return null;
        }
        boolean wantPreferred = preferredInputItemId != null && !preferredInputItemId.isBlank();
        StationAsset.Conversion firstUsable = null;
        for (StationAsset.Conversion c : conversions) {
            if (c == null || c.getCategory() == null || !category.equalsIgnoreCase(c.getCategory())) {
                continue;
            }
            Ingredient repOut = c.primaryOutput();
            String outItem = repOut != null ? repOut.getItemId() : null;
            if (outItem == null || outItem.isBlank()) {
                continue;
            }
            if (!wantPreferred) {
                return c;
            }
            if (firstUsable == null) {
                firstUsable = c;
            }
            if (StationCustody.matchesConversionInput(c, preferredInputItemId, preferredInputResourceTypeIds)) {
                return c;
            }
        }
        return firstUsable;
    }

    /**
     * PURE (decision 56): a representative output ITEM id for a category, used as the picker tab's
     * icon. Null when {@link #representativeConversionFor} finds nothing. Thin wrapper kept for its
     * existing callers/tests; {@link #buildPickerCategories} calls {@link #representativeConversionFor}
     * directly since it needs the whole conversion, not just the output id.
     */
    @Nullable
    static String representativeOutputFor(@Nullable StationAsset.Conversion[] conversions, @Nonnull String category) {
        StationAsset.Conversion rep = representativeConversionFor(conversions, category);
        Ingredient out = rep != null ? rep.primaryOutput() : null;
        return out != null ? out.getItemId() : null;
    }

    /**
     * The picker tab's cost line (maintainer smoke fix, directive (3)): {@code "{qty}x {input} ->
     * {qty}x {output}"}, both sides a client-resolved native item-name {@link Message}
     * ({@link NativeNames#itemNameMsg}). The input side resolves through the SAME helper whether
     * the conversion authors an exact {@code ItemId} or a {@code ResourceTypeId} family (e.g. the
     * sawmill's "any Trunk of this species" input, {@code asset.Ingredient}'s exactly-one-of
     * route): a resource-type id has no native item-name key, so {@code itemNameMsg}'s own
     * existence-probe safely falls through to its prettified-raw fallback rather than handing the
     * client a broken translation key. Null when either side has no resolvable id (defensive; the
     * caller already required a resolvable OUTPUT before calling this, so this only guards a
     * missing/blank INPUT).
     */
    @Nullable
    static Message pickerCostLine(@Nonnull StationAsset.Conversion conversion) {
        Ingredient input = conversion.primaryInput();
        Ingredient output = conversion.primaryOutput();
        if (input == null || output == null) {
            return null;
        }
        String inputId = input.getItemId() != null && !input.getItemId().isBlank()
                ? input.getItemId() : input.getResourceTypeId();
        String outputId = output.getItemId();
        if (inputId == null || inputId.isBlank() || outputId == null || outputId.isBlank()) {
            return null;
        }
        return RpgMsg.tr("ui.station.picker.cost", input.effectiveQuantity(), NativeNames.itemNameMsg(inputId),
                output.effectiveQuantity(), NativeNames.itemNameMsg(outputId));
    }

    /**
     * The sneak+F selection router (decision 50/56, re-scoped by decision 65): opens the
     * multi-output picker, returning {@code true} iff it was opened (the caller then skips the
     * classic engage). Impure (it opens a page + reads the claim/catalog); the DECISION is the pure
     * {@link #decideRoute}, the FILTER math the pure {@link #distinctConversionCategories}.
     *
     * <p>Decision 65 removed the native-bench branch that used to pre-empt the picker here, so this
     * is now a straight picker-or-fall-through. {@code claim} is the block's live custody claim (may
     * be null/foreign) and feeds decision 66's placed-material preview bias below.
     */
    private boolean routeSneakSelection(@Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull Player player,
            @Nonnull UUID playerUuid, @Nonnull StationAsset asset, @Nonnull ActionResolver.ResolvedAction action,
            @Nullable StationCustodyClaim claim, int blockX, int blockY, int blockZ) {
        StationAsset.Conversion[] conversions = allConversionsFor(asset, action);
        List<String> categories = distinctConversionCategories(conversions);
        List<Integer> authoredRows = authoredConversionIndexes(conversions);
        if (decideRoute(true, categories.size(), authoredRows.size()) != Route.PICKER) {
            return false;
        }
        PlayerRef playerRef = PlayerAccess.playerRef(store, ref);
        if (playerRef == null) {
            return false;
        }
        String blockKey = playerRef.getWorldUuid() + ":" + blockX + ":" + blockY + ":" + blockZ;
        // No engine path produces a LOCKED output category (no per-category tool gate exists), so
        // every tab renders unlocked; the page keeps its own knob for whenever one does.
        boolean showLocked = true;
        // Decision 96: AUTHORED rows first (each labeled by its own output item; the default-tier
        // scan runs them ahead of derived rows too), then one tab per derived category.
        List<PickerCategories.Category> tabs = new ArrayList<>();
        Custody custody = action.getCustody();
        List<Custody.ResolvedSocket> sockets = custody != null ? custody.effectiveSockets() : List.of();
        for (int index : authoredRows) {
            PickerCategories.Category row = authoredConversionRow(conversions[index], index);
            if (row != null) {
                tabs.add(row);
            }
        }
        tabs.addAll(buildPickerCategories(conversions, categories, claim, sockets, player));
        if (tabs.size() < 2) {
            // Every row/representative output resolved empty (defensive) - nothing meaningful to
            // show; fall through to the plain engage rather than opening an empty picker.
            return false;
        }
        return RpgStationPickerPage.open(ref, store, tabs, showLocked,
                (selRef, selStore, categoryId) -> onPickerSelect(selRef, selStore, playerUuid, blockKey, categoryId));
    }

    /**
     * PURE (decision 96): the resolved-array indexes of the AUTHORED (non-derived) conversions -
     * the rows the picker offers individually. A {@code FromCrafting}-derived row is excluded by
     * its engine mark, so a station deriving 33 species never explodes into 33 rows.
     */
    @Nonnull
    static List<Integer> authoredConversionIndexes(@Nullable StationAsset.Conversion[] conversions) {
        List<Integer> out = new ArrayList<>();
        if (conversions == null) {
            return out;
        }
        for (int i = 0; i < conversions.length; i++) {
            if (conversions[i] != null && !conversions[i].isDerived()) {
                out.add(i);
            }
        }
        return out;
    }

    /**
     * One AUTHORED conversion's picker row: keyed {@link #conversionRowKey}, labeled and iconed by
     * its own primary OUTPUT item (the row IS a concrete recipe, unlike a category tab), cost line
     * from its own input-to-output shape. Null when the row has no resolvable output item id
     * (defensive; such a row is not runnable either).
     */
    @Nullable
    private static PickerCategories.Category authoredConversionRow(@Nonnull StationAsset.Conversion c,
            int resolvedIndex) {
        Ingredient output = c.primaryOutput();
        String icon = output != null ? output.getItemId() : null;
        if (icon == null || icon.isBlank()) {
            return null;
        }
        return PickerCategories.Category.unlocked(conversionRowKey(resolvedIndex), icon,
                NativeNames.itemNameMsg(icon), pickerCostLine(c));
    }

    /**
     * The material one picker tab should PREVIEW recipes for (decision 66, refined by decision 96):
     * whatever is PLACED in the pile the candidate row actually DRAWS from - the socket named by
     * the category's first conversion's first input (per-entry {@code Socket}, else the first Item
     * socket, the same resolution the consume path uses; the degenerate custody reads its one
     * {@code main} pile, the classic oldest-placed read) - else the player's currently HELD stack,
     * else null (the first-derived fallback).
     *
     * <p>Deliberately NOT gated on claim ownership: the ask is "show the recipes for the block
     * placed in it", and what is physically loaded is the honest preview even when someone else
     * loaded it (a non-owner's engage is denied later by {@code toggle}'s own occupied check, which
     * this preview does not and must not pre-empt).
     */
    @Nullable
    private static String pickerPreviewInputItemId(@Nullable StationCustodyClaim claim, @Nonnull Player player,
            @Nullable StationAsset.Conversion firstCandidate, @Nonnull List<Custody.ResolvedSocket> sockets) {
        if (claim != null && !claim.isEmpty()) {
            Ingredient firstInput = firstCandidate != null ? firstCandidate.primaryInput() : null;
            String socketId = StationCustody.socketIdFor(
                    firstInput != null ? firstInput.getSocket() : null, null, sockets);
            for (String itemId : claim.items(socketId).keySet()) {
                if (itemId != null && !itemId.isBlank()) {
                    return itemId;
                }
            }
        }
        ItemStack held = PlayerAccess.activeHotbarItem(player);
        String heldItemId = held != null ? held.getItemId() : null;
        return heldItemId != null && !heldItemId.isBlank() ? heldItemId : null;
    }

    /**
     * Build the picker's ordered category-tab list (one unlocked tab per category with a resolvable
     * output icon). Maintainer smoke fix: a category id is not itself a localized display name, so
     * each tab's NAME is its representative output item's own native item name ({@link
     * NativeNames#itemNameMsg}, client-resolved in the viewer's own locale - no hand-authored
     * per-category lang key needed), and its COST LINE is that same representative conversion's
     * input-to-output shape ({@link #pickerCostLine}).
     *
     * <p>Decision 66: the preview material (+ its resource-type family) biases each tab onto the
     * conversion that consumes the material actually loaded/held, so a sawmill full of oak
     * previews Oak Planks / Oak Decorative / Oak Ornate instead of three Blackwood tabs. Decision
     * 96 resolves that material PER TAB from the pile the tab's own first candidate draws from
     * ({@link #pickerPreviewInputItemId}); on a single-pile station every tab reads the same pile,
     * so the strip stays internally consistent exactly as before.
     */
    @Nonnull
    private static List<PickerCategories.Category> buildPickerCategories(
            @Nullable StationAsset.Conversion[] conversions, @Nonnull List<String> categories,
            @Nullable StationCustodyClaim claim, @Nonnull List<Custody.ResolvedSocket> sockets,
            @Nonnull Player player) {
        List<PickerCategories.Category> tabs = new ArrayList<>(categories.size());
        for (String cat : categories) {
            String previewInputItemId = pickerPreviewInputItemId(claim, player,
                    representativeConversionFor(conversions, cat), sockets);
            StationAsset.Conversion rep = representativeConversionFor(conversions, cat, previewInputItemId,
                    liveResourceTypeIdsOf(previewInputItemId));
            Ingredient repOutput = rep != null ? rep.primaryOutput() : null;
            if (repOutput == null) {
                continue; // no representative item to render as the tab icon; skip this category
            }
            String icon = repOutput.getItemId();
            Message name = NativeNames.itemNameMsg(icon);
            Message cost = pickerCostLine(rep);
            tabs.add(PickerCategories.Category.unlocked(cat, icon, name, cost));
        }
        return tabs;
    }

    /**
     * The picker's {@code onSelect} callback (runs on a page-event thread with no command buffer):
     * record the choice as this player's PENDING selection at that block. The player's next plain-F
     * engage at the same block reads it ({@link #peekPendingCategory}) into the new session's
     * {@code chosenOutputCategory}, and clears it only once that engage commits
     * ({@link #clearPendingCategory}). A localized toast advertises "press F to begin".
     */
    private void onPickerSelect(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
            @Nonnull UUID playerUuid, @Nonnull String blockKey, @Nonnull String categoryId) {
        pendingByPlayer.put(playerUuid, new PendingSelection(blockKey, categoryId));
        PlayerRef pr = PlayerAccess.playerRef(store, ref);
        if (pr != null) {
            toast(pr, RpgMsg.tr("ui.station.picker.selected"));
        }
    }

    /**
     * READ this player's pending picker choice IFF it was made at {@code blockKey} (a stale choice
     * for another block is left in place, not applied). Returns the chosen category id, or null
     * when there is no matching pending choice (the all-categories default).
     *
     * <p>Deliberately a PEEK, paired with {@link #clearPendingCategory} once an engage commits. A
     * press can still be denied for half a dozen reasons after the choice is read (no materials,
     * inventory full, world at its session ceiling, a busy or unreachable anchor, no seat), and
     * consuming the selection on the way past those denials silently threw away what the player
     * picked: their next plain-F press then ran the first-authored default instead, with nothing
     * said.
     */
    @Nullable
    private String peekPendingCategory(@Nonnull UUID playerUuid, @Nonnull String blockKey) {
        PendingSelection pending = pendingByPlayer.get(playerUuid);
        return pending != null && pending.blockKey().equals(blockKey) ? pending.category() : null;
    }

    /** Drop this player's pending picker choice once a session at {@code blockKey} has committed to it. */
    private void clearPendingCategory(@Nonnull UUID playerUuid, @Nonnull String blockKey) {
        PendingSelection pending = pendingByPlayer.get(playerUuid);
        if (pending != null && pending.blockKey().equals(blockKey)) {
            pendingByPlayer.remove(playerUuid, pending);
        }
    }

    /** PURE: a conversion's effective per-cycle pace override in ms, or {@code 0} when it authors none. */
    private static long effectiveConversionDurationMs(@Nonnull StationAsset.Conversion c) {
        Long d = c.getDurationMs();
        return d != null && d > 0 ? d : 0L;
    }

    /**
     * Scan {@code conversions} (the caller's already action-resolved and tier-ordered
     * {@code StationCatalog.resolvedConversions} result) in order; the FIRST whose input the
     * inventory satisfies wins. {@code NO_ROOM} is reported only when some conversion had its
     * input but lacked output room.
     *
     * <p><b>Route coverage on this route:</b> a {@code Tags} input counts the combined container's
     * matching stacks directly (there is no native batch check for our tag-map shape); a MATCH-ANY
     * (route-less) input never matches here - "anything" is a statement about a station's own
     * placed pile, and a scan that could drain arbitrary stacks out of a player's open inventory
     * would consume valuables nobody offered. Such a row simply is not runnable without custody
     * (the validator flags the authoring); {@code IsExactSet} is likewise inert on this route.
     */
    @Nonnull
    private ConversionCheck firstRunnableConversion(@Nonnull Player player,
            @Nullable StationAsset.Conversion[] conversions) {
        if (conversions == null || conversions.length == 0) {
            return new ConversionCheck(ConversionState.NO_INPUTS);
        }
        boolean sawInputWithoutRoom = false;
        try {
            var combined = PlayerAccess.combinedBackpackStorageHotbar(player);
            for (StationAsset.Conversion c : conversions) {
                if (!runnableShape(c) || hasMatchAnyInput(c)) {
                    continue;
                }
                // The exact-item entries are checked as ONE batch (two entries naming the same item
                // must not each pass against the same stack); resource-family entries have no batch
                // API, so they are checked individually, and tag entries count the container walk.
                List<ItemStack> itemInputs = new ArrayList<>();
                boolean hasEveryInput = true;
                for (Ingredient in : c.getInput()) {
                    int need = in.effectiveQuantity();
                    if (in.hasTagsRoute()) {
                        if (InventoryIngredients.countMatching(combined,
                                liveIngredientMatcher(in)) < need) {
                            hasEveryInput = false;
                            break;
                        }
                    } else if (isResourceRoute(in)) {
                        if (!combined.canRemoveResource(new ResourceQuantity(ingredientRef(in), need))) {
                            hasEveryInput = false;
                            break;
                        }
                    } else {
                        itemInputs.add(new ItemStack(ingredientRef(in), need));
                    }
                }
                if (!hasEveryInput || (!itemInputs.isEmpty() && !combined.canRemoveItemStacks(itemInputs))) {
                    continue;
                }
                if (!InventoryGrant.canAddAll(player, outputStacks(c))) {
                    sawInputWithoutRoom = true;
                    continue;
                }
                return new ConversionCheck(ConversionState.RUNNABLE, c, effectiveConversionDurationMs(c));
            }
        } catch (Throwable t) {
            Log.warn("STATION inventory check failed: " + t.getMessage());
        }
        return new ConversionCheck(
                sawInputWithoutRoom ? ConversionState.NO_ROOM : ConversionState.NO_INPUTS);
    }

    /**
     * PURE: is this conversion a runnable SHAPE - both sides authored, every input carrying at
     * most one route (a route-less input is the legal custody match-any), every output an exact
     * non-blank item id? A malformed conversion is skipped by both runnable scans (the validator
     * flags it at author time).
     */
    private static boolean runnableShape(@Nullable StationAsset.Conversion c) {
        if (c == null || !c.isComplete()) {
            return false;
        }
        for (Ingredient in : c.getInput()) {
            if (in == null || in.routeCount() > 1) {
                return false;
            }
        }
        for (Ingredient out : c.getOutput()) {
            if (out == null || out.getItemId() == null || out.getItemId().isBlank()) {
                return false;
            }
        }
        return true;
    }

    /** PURE: does any input of {@code c} take the route-less MATCH-ANY form (custody-only)? */
    private static boolean hasMatchAnyInput(@Nonnull StationAsset.Conversion c) {
        for (Ingredient in : c.getInput()) {
            if (in != null && in.isMatchAny()) {
                return true;
            }
        }
        return false;
    }

    /**
     * The LIVE item-id matcher for one ingredient, all four routes (exact / family / tags /
     * match-any), with the identity resolvers wired to the live asset map - the one seam every
     * engine-side count and drain builds its predicate through.
     */
    @Nonnull
    static Predicate<String> liveIngredientMatcher(@Nonnull Ingredient in) {
        return StationCustody.ingredientEntryMatcher(in,
                StationService::liveResourceTypeIdsOf, StationService::liveRawTagsOf);
    }

    /**
     * PURE: an ingredient's live lookup ref - its ResourceTypeId family, else its exact ItemId;
     * null when neither is authored.
     */
    @Nullable
    private static String ingredientRef(@Nullable Ingredient in) {
        if (in == null) {
            return null;
        }
        String resource = in.getResourceTypeId();
        if (resource != null && !resource.isBlank()) {
            return resource;
        }
        String item = in.getItemId();
        return item != null && !item.isBlank() ? item : null;
    }

    /** PURE: does this ingredient take the native resource-type FAMILY route rather than an exact item id? */
    private static boolean isResourceRoute(@Nullable Ingredient in) {
        return in != null && in.getResourceTypeId() != null && !in.getResourceTypeId().isBlank();
    }

    /** Every output of {@code c} as an {@link ItemStack}, for the one all-outputs-fit room check. */
    @Nonnull
    private static List<ItemStack> outputStacks(@Nonnull StationAsset.Conversion c) {
        Ingredient[] outputs = c.getOutput();
        List<ItemStack> stacks = new ArrayList<>(outputs.length);
        for (Ingredient out : outputs) {
            stacks.add(new ItemStack(out.getItemId(), out.effectiveQuantity()));
        }
        return stacks;
    }

    /**
     * The custody-sourced sibling of {@link #firstRunnableConversion} (design section 9.4): the
     * SAME action-resolved {@code conversions} scan, but availability reads {@code claim} (the
     * placed-input pouch) instead of the player's live inventory - output room is STILL checked
     * against the player's real inventory (only the input side moved into custody at placement;
     * {@code Produce} always writes {@code To: Inventory}). Each input is counted against the
     * SOCKET pile it addresses (its own {@code Socket}, else the first Item socket -
     * {@value StationCustodyClaim#MAIN_PILE} for a degenerate custody), so a set recipe drawing
     * from two sockets needs each side in ITS OWN pile. A null/empty {@code claim} always yields
     * {@code NO_INPUTS} (an empty custody station behaves exactly like an out-of-materials one,
     * so the existing idle-practice fallback in {@link #toggle}/{@link #runCycle} applies
     * unchanged).
     */
    @Nonnull
    private ConversionCheck firstRunnableConversionFromCustody(@Nullable StationCustodyClaim claim,
            @Nonnull Player player, @Nullable StationAsset.Conversion[] conversions,
            @Nonnull List<Custody.ResolvedSocket> sockets, @Nullable String socketOverride) {
        if (conversions == null || conversions.length == 0 || claim == null) {
            return new ConversionCheck(ConversionState.NO_INPUTS);
        }
        boolean sawInputWithoutRoom = false;
        try {
            Function<String, String> refusedPieceOf = StationMetadataGuard.refusedPieces(claim);
            for (StationAsset.Conversion c : conversions) {
                if (!runnableShape(c)) {
                    continue;
                }
                // The metadata guard, whatever route the row came by: a row that would consume a
                // single-item socket's real stack carrying data nobody declared disposable is not
                // runnable, so the piece answers as no input, exactly as the fallback routes answer it.
                if (StationMetadataGuard.consumesRefusedPiece(c, sockets, socketOverride, refusedPieceOf,
                        StationService::liveResourceTypeIdsOf, StationService::liveRawTagsOf)) {
                    continue;
                }
                boolean hasEveryInput = true;
                for (Ingredient in : c.getInput()) {
                    String socketId = StationCustody.socketIdFor(in.getSocket(), socketOverride, sockets);
                    int have = StationCustody.availableInPile(claim.items(socketId),
                            StationCustody.ingredientEntryMatcher(in,
                                    StationService::liveResourceTypeIdsOf, StationService::liveRawTagsOf));
                    if (have < in.effectiveQuantity()) {
                        hasEveryInput = false;
                        break;
                    }
                }
                if (!hasEveryInput) {
                    continue;
                }
                // The IsExactSet knob: the row matches only while the pile(s) it draws from hold
                // nothing beyond its own inputs; a contaminated pile just skips this row and the
                // scan falls through to the next (typically looser) one.
                if (c.effectiveIsExactSet() && !StationCustody.exactSetSatisfied(c,
                        claim::items, sockets,
                        StationService::liveResourceTypeIdsOf, StationService::liveRawTagsOf)) {
                    continue;
                }
                if (!InventoryGrant.canAddAll(player, outputStacks(c))) {
                    sawInputWithoutRoom = true;
                    continue;
                }
                return new ConversionCheck(ConversionState.RUNNABLE, c, effectiveConversionDurationMs(c));
            }
        } catch (Throwable t) {
            Log.warn("STATION custody check failed: " + t.getMessage());
        }
        return new ConversionCheck(
                sawInputWithoutRoom ? ConversionState.NO_ROOM : ConversionState.NO_INPUTS);
    }

    /**
     * How many more cycles {@code inputs} can feed, reading availability through
     * {@code availableFor}: the minimum, over every input, of what is on hand divided by what one
     * cycle needs. {@code availableFor} already answers a route-less MATCH-ANY input correctly for
     * whichever pile it reads (the whole pile on the custody route, since {@link
     * #firstRunnableConversionFromCustody} counts one there too; never called for one on the
     * inventory route, since {@link #firstRunnableConversion} never selects such a conversion as
     * RUNNABLE in the first place), so this fold does not special-case it. {@code null}/empty
     * inputs, or an input set with nothing countable (every need {@code <= 0}), answer 0.
     *
     * <p>The pure fold behind the session-progress HUD row's fill ({@code
     * StationSession#feedableCyclesAtStart}, {@code notifySessionCycle}): {@code
     * feedableCyclesFromInventory}/{@code feedableCyclesFromCustody} below feed it the SAME
     * per-ingredient matcher ({@link #liveIngredientMatcher}, wrapping {@link
     * StationCustody#ingredientEntryMatcher}) {@link #firstRunnableConversion}/
     * {@link #firstRunnableConversionFromCustody} resolve availability with, so a count and a
     * runnability check never disagree on what qualifies.
     */
    private static int feedableCycles(@Nullable Ingredient[] inputs,
            @Nonnull java.util.function.ToIntFunction<Ingredient> availableFor) {
        if (inputs == null || inputs.length == 0) {
            return 0;
        }
        int min = Integer.MAX_VALUE;
        boolean any = false;
        for (Ingredient in : inputs) {
            if (in == null) {
                continue;
            }
            int need = in.effectiveQuantity();
            if (need <= 0) {
                continue;
            }
            min = Math.min(min, availableFor.applyAsInt(in) / need);
            any = true;
        }
        return any ? Math.max(0, min) : 0;
    }

    /** {@link #feedableCycles} against the player's live combined inventory - {@link #firstRunnableConversion}'s own pile. */
    private static int feedableCyclesFromInventory(@Nullable Ingredient[] inputs, @Nullable ItemContainer combined) {
        return feedableCycles(inputs, in -> InventoryIngredients.countMatching(combined, liveIngredientMatcher(in)));
    }

    /** {@link #feedableCycles} against a placed-input claim's socket piles - {@link #firstRunnableConversionFromCustody}'s own pile. */
    private static int feedableCyclesFromCustody(@Nullable Ingredient[] inputs, @Nullable StationCustodyClaim claim,
            @Nonnull List<Custody.ResolvedSocket> sockets) {
        return feedableCycles(inputs, in -> {
            String socketId = StationCustody.socketIdFor(in.getSocket(), null, sockets);
            return StationCustody.availableInPile(claim != null ? claim.items(socketId) : null,
                    liveIngredientMatcher(in));
        });
    }

    // ==================== Placed-input custody (chunk-persisted stash) ====================

    /**
     * The block's live custody claim, read as a fresh view over its chunk-persisted stash
     * (ziggfreed-common's {@code BlockStashes} store). Resolved PER TOUCH - there is no
     * authoritative in-memory claim map, so what this answers is always what the chunk holds,
     * across restarts included. {@code null} when the section is not loaded, no stash stands
     * there, or the stash is not this mod's. WORLD-THREAD ONLY, like every chunk read.
     */
    @Nullable
    private static StationCustodyClaim custodyClaimAt(@Nullable World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        try {
            ChunkStore chunkStore = world.getChunkStore();
            Ref<ChunkStore> sectionRef = chunkStore.getChunkSectionReferenceAtBlock(x, y, z);
            if (sectionRef == null || !sectionRef.isValid()) {
                return null;
            }
            Store<ChunkStore> accessor = chunkStore.getStore();
            BlockStash stash = BlockStashes.stashAt(accessor, sectionRef, x, y, z);
            return StationCustodyClaim.of(stash, x, y, z,
                    () -> BlockStashes.markDirty(accessor, sectionRef));
        } catch (Throwable t) {
            Log.fine("STATION custody read failed at (" + x + ", " + y + ", " + z + "): " + t.getMessage());
            return null;
        }
    }

    /** {@link #custodyClaimAt(World, int, int, int)} keyed by a {@code "<worldUuid>:<x>:<y>:<z>"} block key. */
    @Nullable
    private static StationCustodyClaim custodyClaimAt(@Nullable World world, @Nullable String blockKey) {
        if (blockKey == null) {
            return null;
        }
        int[] coords = StationAnchors.parseCoords(blockKey);
        return coords != null ? custodyClaimAt(world, coords[0], coords[1], coords[2]) : null;
    }

    /**
     * The block's claim, CREATED when absent: mints the stash on the block's own chunk section,
     * stamps this mod's tag plus the owner (whole-stash and {@code main}-pile alike, so the record
     * survives a save), and hands back the view. {@code null} when the section is not loaded, the
     * stash store is unregistered, or a stash belonging to ANOTHER consumer already stands at the
     * block (never adopted, never clobbered).
     */
    @Nullable
    private static StationCustodyClaim ensureClaimAt(@Nullable World world, @Nonnull UUID ownerId,
            @Nonnull String stationId, @Nonnull String actionId, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        try {
            ChunkStore chunkStore = world.getChunkStore();
            Ref<ChunkStore> sectionRef = chunkStore.getChunkSectionReferenceAtBlock(x, y, z);
            if (sectionRef == null || !sectionRef.isValid()) {
                return null;
            }
            Store<ChunkStore> accessor = chunkStore.getStore();
            BlockStash stash = BlockStashes.ensureStashAt(accessor, sectionRef, x, y, z);
            if (stash == null) {
                return null;
            }
            String tag = stash.getTag();
            if (tag == null) {
                StationCustodyClaim.stampNewStash(stash, ownerId, stationId, actionId);
                BlockStashes.markDirty(accessor, sectionRef);
            } else if (!StationCustodyClaim.isOurTag(tag)) {
                Log.warn("STATION block (" + x + ", " + y + ", " + z + ") already carries another"
                        + " consumer's stash ('" + tag + "') - refusing to store placed input there");
                return null;
            } else if (StationCustodyClaim.stationIdOfTag(tag) == null) {
                // OUR tag but no custody half yet: a pattern-activated anchor being engaged for
                // the first time. Stamp the custody identity in; the pattern segment is preserved.
                StationCustodyClaim.stampNewStash(stash, ownerId, stationId, actionId);
                BlockStashes.markDirty(accessor, sectionRef);
            }
            return StationCustodyClaim.of(stash, x, y, z,
                    () -> BlockStashes.markDirty(accessor, sectionRef));
        } catch (Throwable t) {
            Log.warn("STATION custody create failed at (" + x + ", " + y + ", " + z + "): " + t.getMessage());
            return null;
        }
    }

    /**
     * Removes the block's stash outright (the section marks itself dirty). What becomes of the
     * contents is the caller's business, settled before this call - every remover hands back or
     * drops the items first.
     */
    private static boolean removeStashAt(@Nonnull World world, int x, int y, int z) {
        try {
            ChunkStore chunkStore = world.getChunkStore();
            Ref<ChunkStore> sectionRef = chunkStore.getChunkSectionReferenceAtBlock(x, y, z);
            if (sectionRef == null || !sectionRef.isValid()) {
                return false;
            }
            return BlockStashes.removeStashAt(chunkStore.getStore(), sectionRef, x, y, z);
        } catch (Throwable t) {
            Log.fine("STATION custody remove failed at (" + x + ", " + y + ", " + z + "): " + t.getMessage());
            return false;
        }
    }

    /**
     * {@link #removeStashAt} for a block that STILL STANDS (a drained claim, a hand-back): a stash
     * carrying a multiblock-structure pattern mark is not removed but DEMOTED to its pattern-only
     * shape (tag kept, custody half and owner dropped), because the mark is what lets a later ring
     * break find and revert the standing build - and dropping the owner keeps the emptied station
     * open to whoever places next, exactly as a full removal would have. A markless stash removes
     * as before; the block-GONE path ({@link #onCustodyBlockBroken}) keeps the full removal, since
     * the structure bookkeeping goes with the block.
     */
    private static boolean removeOrDemoteStashAt(@Nonnull World world, int x, int y, int z) {
        try {
            ChunkStore chunkStore = world.getChunkStore();
            Ref<ChunkStore> sectionRef = chunkStore.getChunkSectionReferenceAtBlock(x, y, z);
            if (sectionRef == null || !sectionRef.isValid()) {
                return false;
            }
            Store<ChunkStore> accessor = chunkStore.getStore();
            BlockStash stash = BlockStashes.stashAt(accessor, sectionRef, x, y, z);
            String tag = stash != null ? stash.getTag() : null;
            if (StationCustodyClaim.patternIdOfTag(tag) == null) {
                return BlockStashes.removeStashAt(accessor, sectionRef, x, y, z);
            }
            stash.setTag(StationCustodyClaim.demotedToPatternOnly(tag));
            stash.setOwner(null);
            // The custody clocks go with the custody half: a demoted stash keeps only its
            // structure mark, so a doneness window stamp (ProgressGameTime) or an unattended
            // catch-up stamp (LastGameTime) left behind would be stale bookkeeping over nothing.
            stash.setProgressGameTime(null);
            stash.setLastGameTime(null);
            Map<String, StashPile> piles = stash.getPiles();
            if (piles != null) {
                piles.clear();
            }
            BlockStashes.markDirty(accessor, sectionRef);
            return true;
        } catch (Throwable t) {
            Log.fine("STATION custody remove/demote failed at (" + x + ", " + y + ", " + z + "): "
                    + t.getMessage());
            return false;
        }
    }

    /** Package-private accessor for {@code StationStepHandlers}' {@code Consume From:"Custody"}/Stamp routes. */
    @Nullable
    StationCustodyClaim custodyClaimFor(@Nonnull StationSession s, @Nullable String blockKey) {
        return custodyClaimAt(sessionWorld(s), blockKey);
    }

    /**
     * Drops EVERY socket's volatile display handle at {@code blockKey} and despawns each prop (a
     * no-op when none stands) - the whole-block form the break/removal paths use. A {@code null}
     * commandBuffer (a shutdown-adjacent path) leaves the entities behind; they are
     * {@code NonSerialized}, so they cannot survive a restart regardless.
     */
    private void despawnDisplay(@Nullable String blockKey, @Nullable CommandBuffer<EntityStore> commandBuffer) {
        if (blockKey == null) {
            return;
        }
        String prefix = blockKey + StationCustodyRetrieval.SOCKET_KEY_SEPARATOR;
        for (String key : new ArrayList<>(displayByBlock.keySet())) {
            if (!key.startsWith(prefix)) {
                continue;
            }
            DisplayHandle handle = displayByBlock.remove(key);
            if (handle != null) {
                StationCustodyDisplay.despawn(handle.ref(), commandBuffer);
            }
        }
    }

    /** Drops ONE socket's volatile display handle at {@code blockKey} and despawns its prop (retrieval's per-pile form). */
    private void despawnDisplay(@Nullable String blockKey, @Nonnull String socketId,
            @Nullable CommandBuffer<EntityStore> commandBuffer) {
        if (blockKey == null) {
            return;
        }
        DisplayHandle handle = displayByBlock.remove(StationCustodyRetrieval.displayKey(blockKey, socketId));
        if (handle != null) {
            StationCustodyDisplay.despawn(handle.ref(), commandBuffer);
        }
    }

    /**
     * Spawns the placed-input display prop for ONE socket of {@code blockKey} when
     * {@code displayGroup} is authored and no live prop stands for that socket yet, recording the
     * handle (ref + network id) under the composite {@code (blockKey, socketId)} key press-F
     * retrieval matches against - each socket renders its own prop, and a socket with no
     * {@code Display} renders nothing. The visual is the pile's metadata-bearing
     * {@link StationCustodyClaim#uniqueStack(String)} when set, else a one-quantity stack of
     * {@code visualItemId}.
     */
    private boolean spawnDisplayIfAbsent(@Nonnull String blockKey, @Nonnull String socketId,
            @Nullable Custody.Display displayGroup, @Nonnull StationCustodyClaim claim,
            @Nullable String visualItemId, @Nonnull CommandBuffer<EntityStore> commandBuffer,
            int x, int y, int z) {
        String displayKey = StationCustodyRetrieval.displayKey(blockKey, socketId);
        if (displayGroup == null || visualItemId == null || visualItemId.isBlank()
                || displayByBlock.containsKey(displayKey)) {
            return false;
        }
        ItemStack unique = claim.uniqueStack(socketId);
        ItemStack visualStack = unique != null ? unique : new ItemStack(visualItemId, 1);
        StationCustodyDisplay.Spawned spawned = StationCustodyDisplay.spawn(commandBuffer, visualStack,
                displayGroup, x, y, z);
        if (spawned != null) {
            // Both halves land together: the ref AND the network id the prop was built with, so
            // press-F retrieval never has to read a live NetworkId component back off the entity.
            displayByBlock.put(displayKey, new DisplayHandle(spawned.ref(), spawned.networkId(), displayGroup));
            return true;
        }
        return false;
    }

    /**
     * A step's per-beat {@code Display} overlay on the worked piece's prop: the socket a
     * {@code Display}-targeted moment addresses ({@link #displaySocketIdFor}) has its prop
     * RESPAWNED with the overlay laid over the socket's own group ({@link Custody.Display#overlaid}),
     * so a beat can lift, turn or enlarge the piece; a prop already wearing that exact look is
     * left standing. Nothing happens when the socket shows no prop, its pile is empty, or the
     * session's world is gone. The respawned prop keeps the pile's real stack as its visual, so a
     * placed piece looks like itself.
     */
    void applyStepDisplay(@Nonnull StationSession s, @Nonnull StationStep step,
                          @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        try {
            String socketId = displaySocketIdFor(s);
            Custody.Display base = socketId != null ? socketDisplayFor(s, socketId) : null;
            if (socketId == null || base == null) {
                return;
            }
            Custody.Display effective = Custody.Display.overlaid(base, step.getDisplay());
            String displayKey = StationCustodyRetrieval.displayKey(s.blockKey, socketId);
            DisplayHandle live = displayByBlock.get(displayKey);
            if (live != null && Custody.Display.sameLook(live.shown(), effective)) {
                return;
            }
            World world = sessionWorld(s);
            StationCustodyClaim claim = world != null ? custodyClaimAt(world, s.blockX, s.blockY, s.blockZ) : null;
            if (claim == null || (claim.isEmpty(socketId) && claim.uniqueStack(socketId) == null)) {
                return;
            }
            despawnDisplay(s.blockKey, socketId, commandBuffer);
            if (spawnDisplayIfAbsent(s.blockKey, socketId, effective, claim, oldestPlacedItemId(claim, socketId),
                    commandBuffer, s.blockX, s.blockY, s.blockZ)) {
                // Remembered past the prop's despawn, so a cue aimed at the piece after a Convert
                // beat consumed it lands where it last stood (displayRestingPosition).
                rememberShownDisplay(s.shownDisplays, socketId, effective);
            }
        } catch (Throwable t) {
            Log.fine("STATION step display overlay failed at '" + s.stationId + "': " + t.getMessage());
        }
    }

    /**
     * The display self-heal: a stash that survived a restart (or a chunk reload) has its volatile
     * props respawned from the persisted contents - EVERY socket with a {@code Display} group and
     * a non-empty pile gets its own. The display knobs come from the CLAIM's own station/action
     * (not the presser's selection), so the props always render the vocabulary of whoever loaded
     * the block. Reached from BOTH the unattended pass's hydrate walk (props reappear within one
     * pass of the section loading, under its per-pass spawn budget) and the first-touch paths
     * (belt and braces - a world with the unattended pass throttled far out still heals on
     * touch). Returns how many props actually spawned, for the hydrate pass's budget.
     */
    private int respawnDisplayIfMissing(@Nonnull StationCustodyClaim claim, @Nonnull String blockKey,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        int spawned = 0;
        try {
            StationAsset asset = StationCatalog.getInstance().getStation(claim.stationId);
            Custody custody = asset != null
                    ? ActionResolver.resolve(asset, claim.actionId).getCustody() : null;
            if (custody == null) {
                return 0;
            }
            for (Custody.ResolvedSocket socket : custody.effectiveSockets()) {
                if (socket.display() == null
                        || (claim.isEmpty(socket.id()) && claim.uniqueStack(socket.id()) == null)) {
                    continue;
                }
                if (spawnDisplayIfAbsent(blockKey, socket.id(), socket.display(), claim,
                        oldestPlacedItemId(claim, socket.id()),
                        commandBuffer, claim.blockX, claim.blockY, claim.blockZ)) {
                    spawned++;
                }
            }
        } catch (Throwable t) {
            Log.fine("STATION display respawn failed at " + blockKey + ": " + t.getMessage());
        }
        return spawned;
    }

    /** One socket pile's oldest-placed item id (each tally is insertion-ordered), or {@code null} when empty. */
    @Nullable
    private static String oldestPlacedItemId(@Nonnull StationCustodyClaim claim, @Nonnull String socketId) {
        for (String itemId : claim.items(socketId).keySet()) {
            if (itemId != null && !itemId.isBlank()) {
                return itemId;
            }
        }
        return null;
    }

    /**
     * Is ANY live session working {@code blockKey} right now - as its primary block, or as one of
     * its claimed anchors?
     *
     * <p>{@link #byBlock} alone cannot answer this. The engage claim only writes that map for an
     * EXCLUSIVE station's primary block (a {@code Block.Exclusive: false} station legitimately
     * allows two concurrent sessions at one block, which a single-owner map cannot represent), so
     * a shared bench governed by {@code Custody} had NOTHING standing between a press-F retrieval
     * and the materials its own running session was mid-way through consuming. The occupancy map
     * stays the fast path; the live-session sweep is the correctness backstop, run once per press
     * over sessions that have not stopped - a cold path bounded by the players online.
     */
    private boolean sessionWorkingAt(@Nonnull String blockKey) {
        if (byBlock.containsKey(blockKey)) {
            return true;
        }
        for (StationSession s : byPlayer.values()) {
            if (!s.stopped.get()
                    && (blockKey.equals(s.blockKey) || s.anchorBlocks.containsValue(blockKey))) {
                return true;
            }
        }
        return false;
    }

    // ==================== Multi-station anchors (scope-2 wave 3, design 2.2/2.4/2.6) ====================

    /**
     * The refined stop reason for a {@code Consume} phase that found insufficient inputs (design
     * 2.4): a REPEATING program's shortage is the graceful natural end
     * ({@link StopReason#INPUTS_EXHAUSTED}); a non-repeating one keeps today's
     * {@link StopReason#OUT_OF_INPUTS}. Pure, unit-tested.
     */
    @Nonnull
    static StopReason shortInputStopReason(boolean repeating) {
        return repeating ? StopReason.INPUTS_EXHAUSTED : StopReason.OUT_OF_INPUTS;
    }

    /**
     * Warms the lazy station index (design 2.2/m4): records {@code blockKey -> stationId} and, when
     * {@code blockItemId} resolves, the {@code blockItemId -> stationId} learned map a place event /
     * ring scan reads back. Called from every station interaction ({@link #toggle} + the custody /
     * retrieve paths) - a station block is normally interacted with at least once, so it is "seen".
     */
    void registerKnownStationBlock(@Nonnull String blockKey, @Nonnull String stationId,
            @Nullable String blockItemId) {
        knownStationBlocks.put(blockKey, stationId);
        if (blockItemId != null && !blockItemId.isBlank()) {
            stationBlockItemToId.put(blockItemId.toLowerCase(java.util.Locale.ROOT), stationId);
        }
    }

    /**
     * A {@link PlaceBlockEvent} feed (design 2.2/m4, {@link StationBlockPlaceSystem}): when a placed
     * block's item id has been LEARNED as a station block (any prior interaction with that station
     * type), index the new block so a later anchor discovery finds it without a ring scan. A never-
     * before-interacted station type stays undiscovered-by-place until its first interaction (the
     * honest contract). No-op for a non-station item id.
     */
    void onStationBlockPlaced(@Nonnull UUID worldUuid, int x, int y, int z, @Nullable String blockItemId) {
        if (blockItemId == null || blockItemId.isBlank()) {
            return;
        }
        String stationId = stationBlockItemToId.get(blockItemId.toLowerCase(java.util.Locale.ROOT));
        if (stationId != null) {
            knownStationBlocks.put(StationAnchors.blockKey(worldUuid.toString(), x, y, z), stationId);
        }
    }

    /**
     * Every block ITEM id the asset-derived discovery index resolves to a station, lowercased - the
     * live source behind the {@code rpgstations:station-blocks} Asset Editor dataset (a pattern's
     * {@code Activate.Block} pick list). Empty until {@link #seedStationBlockIndexFromAssets} has
     * run; an empty answer is legitimate there, never an error.
     */
    @Nonnull
    public java.util.Set<String> stationBlockItemIds() {
        return java.util.Set.copyOf(stationBlockItemToId.keySet());
    }

    /**
     * The station id a block ITEM id resolves through the asset-derived discovery index
     * ({@link #seedStationBlockIndexFromAssets}), or null when the block is no station.
     * {@code PatternCatalog} reads it to derive which station a pattern's {@code Activate.Block}
     * becomes (the Block-socket HOLD exclusion and the post-activation index feed both key off it).
     */
    @Nullable
    String stationIdForBlockItem(@Nullable String blockItemId) {
        if (blockItemId == null || blockItemId.isBlank()) {
            return null;
        }
        return stationBlockItemToId.get(blockItemId.toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Stops EVERY live session working {@code blockKey} - as its primary block, or holding it as a
     * claimed remote anchor - with {@link StopReason#STRUCTURE_LOST} ({@code StationStructures}'
     * revert path: the multiblock shape is gone, so the station there is about to become a plain
     * block). The sweep mirrors {@link #sessionWorkingAt}'s shape: {@link #byBlock} alone cannot
     * answer a non-exclusive station's sessions, so every live session is checked once - a cold
     * path bounded by the players online, run only when a standing shape actually broke.
     */
    void stopSessionsForStructureLost(@Nonnull String blockKey, @Nonnull Store<EntityStore> store,
            @Nullable CommandBuffer<EntityStore> commandBuffer) {
        for (StationSession s : new ArrayList<>(byPlayer.values())) {
            if (!s.stopped.get()
                    && (blockKey.equals(s.blockKey) || s.anchorBlocks.containsValue(blockKey))) {
                stop(s, StopReason.STRUCTURE_LOST, store, commandBuffer);
            }
        }
    }

    /**
     * DERIVES the {@code blockItemId -> stationId} discovery index straight out of the native
     * assets, with ZERO extra authoring (maintainer ruling, AV wave). Before this existed the index
     * was LEARNED only - a press of F on a station block was the sole way an item id ever entered it
     * - so on a cold server (a restart, or a world where nobody has interacted yet) the ring scan and
     * the {@code PlaceBlockEvent} feed both missed every block and anchor discovery denied
     * {@code ui.station.anchor_missing} for old AND freshly placed station blocks alike.
     *
     * <p>The derivation is the inverse of how a station block is authored: a station block's
     * {@code BlockType.Interactions.Use} names a {@code RootInteraction} whose entries include this
     * mod's own {@code {"Type":"rpg_station_use","Station":"<id>"}}. So pass 1 walks the
     * {@link RootInteraction} asset map and collects {@code rootInteractionId -> stationId} for every
     * root interaction carrying a decoded {@link StationUseInteraction} (a small set - one per
     * station block type in every installed pack); pass 2 walks the {@link BlockType} asset map once
     * and pairs each block's own item id ({@link BlockType#getItem()}, the SAME accessor
     * {@link #blockItemIdAt} reads back in the world, so state variants fold onto their base item by
     * construction) with the root interaction its {@code Use} names. {@link StationAnchors
     * #deriveBlockItemIndex} is the pure join.
     *
     * <p>IDEMPOTENT: safe to re-run at every asset fold and once more post-load (a later pack layer
     * can add both halves). Fully try-guarded at BOTH altitudes - a malformed entry skips with one
     * warn and a total failure logs and returns, never throwing into the asset fold.
     */
    public void seedStationBlockIndexFromAssets() {
        try {
            Map<String, String> interactionToStation = new HashMap<>();
            for (Map.Entry<String, RootInteraction> e : RootInteraction.getAssetMap().getAssetMap().entrySet()) {
                try {
                    String stationId = stationIdOfRootInteraction(e.getValue());
                    if (stationId != null) {
                        interactionToStation.put(e.getKey(), stationId);
                    }
                } catch (Throwable t) {
                    Log.warn("STATION discovery seed skipped RootInteraction '" + e.getKey() + "': " + t.getMessage());
                }
            }
            if (interactionToStation.isEmpty()) {
                return;
            }
            List<StationAnchors.BlockUse> blockUses = new ArrayList<>();
            for (Map.Entry<String, BlockType> e : BlockType.getAssetMap().getAssetMap().entrySet()) {
                try {
                    BlockType blockType = e.getValue();
                    if (blockType == null) {
                        continue;
                    }
                    String useId = blockType.getInteractions().get(InteractionType.Use);
                    if (useId == null || useId.isBlank()) {
                        continue;
                    }
                    Item item = blockType.getItem();
                    if (item != null) {
                        blockUses.add(new StationAnchors.BlockUse(item.getId(), useId));
                    }
                } catch (Throwable t) {
                    Log.warn("STATION discovery seed skipped BlockType '" + e.getKey() + "': " + t.getMessage());
                }
            }
            Map<String, String> derived = StationAnchors.deriveBlockItemIndex(interactionToStation, blockUses);
            if (derived.isEmpty()) {
                return;
            }
            stationBlockItemToId.putAll(derived);
            Log.info("STATION discovery index: derived " + derived.size()
                    + " station block item id(s) from native assets: " + derived);
        } catch (Throwable t) {
            Log.warn("STATION discovery index derivation failed: " + t.getMessage(), t);
        }
    }

    /**
     * The station id a {@code RootInteraction} runs, or {@code null} when none of its interaction
     * entries is one of this mod's own {@code rpg_station_use} handlers. The engine has already
     * decoded the object form into a live {@link StationUseInteraction} (its {@code Station} leaf is
     * a real codec field), so this is an {@code instanceof} read, never a JSON re-parse.
     */
    @Nullable
    private static String stationIdOfRootInteraction(@Nullable RootInteraction root) {
        if (root == null) {
            return null;
        }
        String[] interactionIds = root.getInteractionIds();
        if (interactionIds == null) {
            return null;
        }
        for (String interactionId : interactionIds) {
            if (interactionId == null || interactionId.isBlank()) {
                continue;
            }
            Interaction interaction = Interaction.getAssetMap().getAsset(interactionId);
            if (interaction instanceof StationUseInteraction stationUse) {
                String stationId = stationUse.getStationId();
                if (stationId != null && !stationId.isBlank()) {
                    return stationId;
                }
            }
        }
        return null;
    }

    /**
     * Every station id at least one KNOWN station block resolves to (the derived seed plus anything
     * learned since). The validator reads this to flag an anchor naming a station no block maps to;
     * an EMPTY set means "not seeded yet" (a cold unit JVM, or a fold before the native asset maps
     * settled), never "nothing is discoverable" - callers must fail open on it.
     */
    @Nonnull
    java.util.Set<String> discoverableStationIds() {
        return java.util.Set.copyOf(stationBlockItemToId.values());
    }

    /**
     * Discovers the NEAREST placed block resolving to station {@code wantStationId} within
     * {@code radius} horizontal blocks of the primary block, SAME world (design 2.2): the lazy
     * index first (a cheap {@link #knownStationBlocks} scan), then ONE bounded ring scan
     * ({@link StationAnchors#ringOffsets}) over the live block ids as a last resort. Returns the
     * discovered blockKey (also re-indexing a ring-scan hit for next time), or {@code null} when no
     * matching block is reachable within the bound.
     */
    @Nullable
    private String discoverAnchorBlock(@Nonnull World world, @Nonnull UUID worldUuid, int px, int py, int pz,
            @Nonnull String wantStationId, int radius) {
        String want = wantStationId.toLowerCase(java.util.Locale.ROOT);
        long radiusSq = (long) radius * radius;
        String worldPrefix = StationAnchors.worldPrefix(worldUuid.toString());
        // 1) the lazy index (cheap): nearest matching seen block in this world within the radius.
        String bestKey = null;
        long bestDistSq = Long.MAX_VALUE;
        for (Map.Entry<String, String> e : knownStationBlocks.entrySet()) {
            if (!e.getKey().startsWith(worldPrefix) || !want.equals(e.getValue().toLowerCase(java.util.Locale.ROOT))) {
                continue;
            }
            int[] coords = StationAnchors.parseCoords(e.getKey());
            if (coords == null || (coords[0] == px && coords[1] == py && coords[2] == pz)) {
                continue; // skip the primary block itself
            }
            long distSq = StationAnchors.horizontalDistSq(px, pz, coords[0], coords[2]);
            if (distSq <= radiusSq && distSq < bestDistSq) {
                bestDistSq = distSq;
                bestKey = e.getKey();
            }
        }
        if (bestKey != null) {
            return bestKey;
        }
        // 2) bounded ring scan (last resort, engage is cold): the FIRST offset (nearest-ordered)
        // whose block's item id learns back to the wanted station id wins.
        for (int[] off : StationAnchors.ringOffsets(radius, StationAnchors.SCAN_Y_SPREAD)) {
            int bx = px + off[0];
            int by = py + off[1];
            int bz = pz + off[2];
            String blockItemId = blockItemIdAt(world, bx, by, bz);
            if (blockItemId == null) {
                continue;
            }
            String stationId = stationBlockItemToId.get(blockItemId.toLowerCase(java.util.Locale.ROOT));
            if (stationId != null && want.equals(stationId.toLowerCase(java.util.Locale.ROOT))) {
                String key = StationAnchors.blockKey(worldUuid.toString(), bx, by, bz);
                knownStationBlocks.put(key, stationId); // re-index for next time
                return key;
            }
        }
        return null;
    }

    /**
     * The result of the engage-time anchor resolution+claim (design 2.2's atomic first-wins claim):
     * either {@link #ok(Map)} carrying the resolved {@code anchorId -> blockKey} map (self included),
     * or a graceful deny with a localized toast key + the station-name arg it interpolates.
     */
    private static final class AnchorResolution {
        /** The refusal wording key behind {@link #denyToast} (its reason names the refusal moment); null on success. */
        @Nullable final String denyKey;
        @Nullable final Map<String, String> anchorBlocks;
        @Nullable final Message denyToast;

        private AnchorResolution(@Nullable Map<String, String> anchorBlocks, @Nullable String denyKey,
                @Nullable Message denyToast) {
            this.denyKey = denyKey;
            this.anchorBlocks = anchorBlocks;
            this.denyToast = denyToast;
        }

        static AnchorResolution ok(@Nonnull Map<String, String> anchorBlocks) {
            return new AnchorResolution(anchorBlocks, null, null);
        }

        static AnchorResolution deny(@Nonnull String denyKey, @Nonnull Message denyToast) {
            return new AnchorResolution(null, denyKey, denyToast);
        }

        boolean denied() {
            return denyToast != null;
        }
    }

    /**
     * Resolves + CLAIMS every declared anchor for {@code action} atomically on the world thread
     * (design 2.2/2.6, gate m5): each anchor discovers its nearest matching placed block (else
     * {@code ui.station.anchor_missing}), which must be reachable by a {@link PuppetNav} solve for
     * any anchor a {@code Walk} step targets (else {@code ui.station.anchor_unreachable} - a
     * DISTINCT toast from the not-found one, AV wave), and must not be busy with its OWN session or hold a
     * non-empty custody claim (else {@code ui.station.anchor_busy}, gate m5). On success every
     * resolved anchor's blockKey is claimed into {@link #byBlock} (first-wins) and returned; the
     * reserved {@code "Self"} anchor maps to the primary block. A single-station action (no
     * {@code Anchors}) returns just {@code Self}.
     *
     * <p>Runs BEFORE the session object is built, so a mid-resolution deny leaves ZERO partial
     * claims (nothing was written until every anchor validated). On success the caller writes the
     * returned map onto the session and the claims are already live in {@link #byBlock}.
     */
    @Nonnull
    private AnchorResolution resolveAndClaimAnchors(@Nonnull World world, @Nonnull UUID worldUuid,
            @Nonnull UUID playerUuid, @Nonnull ActionResolver.ResolvedAction action,
            @Nonnull List<StationStep> programSteps, @Nonnull TransformComponent transform,
            @Nonnull Store<EntityStore> store, int px, int py, int pz, @Nonnull String primaryBlockKey) {
        Map<String, ActionDef.Anchor> declared = action.getAnchors();
        Map<String, String> resolved = new java.util.LinkedHashMap<>();
        resolved.put(ActionDef.Anchor.RESERVED_SELF, primaryBlockKey);
        if (declared == null || declared.isEmpty()) {
            return AnchorResolution.ok(resolved);
        }
        // Over the EFFECTIVE program, not the raw authored one: a step an extension inserted can
        // target an anchor too, and an unchecked walk target fails mid-ritual instead of denying
        // the engage cleanly.
        java.util.Set<String> walkTargets = walkTargetAnchorIds(programSteps);
        Vector3d from = new Vector3d(transform.getPosition());
        List<String> claimed = new ArrayList<>();
        for (Map.Entry<String, ActionDef.Anchor> e : declared.entrySet()) {
            String anchorId = e.getKey();
            ActionDef.Anchor anchor = e.getValue();
            if (anchorId == null || anchorId.isBlank() || anchor == null || anchor.getStation() == null
                    || anchor.getStation().isBlank()) {
                releaseClaimed(claimed, playerUuid);
                return AnchorResolution.deny("ui.station.anchor_missing", RpgMsg.tr("ui.station.anchor_missing",
                        Msg.raw(anchorId != null ? anchorId : ""), 0));
            }
            int radius = StationAnchors.cappedRadius(anchor.effectiveMaxRadiusMeters());
            String blockKey = discoverAnchorBlock(world, worldUuid, px, py, pz, anchor.getStation(), radius);
            if (blockKey == null) {
                releaseClaimed(claimed, playerUuid);
                return AnchorResolution.deny("ui.station.anchor_missing", RpgMsg.tr("ui.station.anchor_missing",
                        anchorStationNameMsg(anchor.getStation()), radius));
            }
            // m5 precedence: refuse a block busy with its own session OR a non-empty custody claim.
            // The claim is read off the block's persisted stash, so a FOREIGN claim placed before a
            // restart still refuses the incoming anchor claim.
            boolean busy = byBlock.containsKey(blockKey) && !playerUuid.equals(byBlock.get(blockKey));
            StationCustodyClaim custodyClaim = custodyClaimAt(world, blockKey);
            boolean custodyBusy = custodyClaim != null && !custodyClaim.isEmpty()
                    && !playerUuid.equals(custodyClaim.ownerId);
            if (!StationAnchors.claimAllowed(busy, custodyBusy)) {
                releaseClaimed(claimed, playerUuid);
                return AnchorResolution.deny("ui.station.anchor_busy", RpgMsg.tr("ui.station.anchor_busy",
                        anchorStationNameMsg(anchor.getStation())));
            }
            // A walk-targeted anchor must be reachable at engage (design 2.3's per-anchor solve);
            // an unreachable walk anchor denies the whole engage gracefully (no partial claims).
            if (walkTargets.contains(anchorId.toLowerCase(java.util.Locale.ROOT))) {
                int[] coords = StationAnchors.parseCoords(blockKey);
                Vector3d to = coords != null
                        ? new Vector3d(coords[0] + 0.5, coords[1] + 1.0, coords[2] + 0.5)
                        : new Vector3d(px + 0.5, py + 1.0, pz + 0.5);
                if (PuppetNav.solve(world, store, from, to, radius) == null) {
                    releaseClaimed(claimed, playerUuid);
                    // Its OWN toast, not anchor_missing: the block WAS found, it just cannot be
                    // walked to. Telling the player "no cooking fire found within 12 blocks" while
                    // one sits in plain sight sends them looking for a station they already have.
                    return AnchorResolution.deny("ui.station.anchor_unreachable",
                            RpgMsg.tr("ui.station.anchor_unreachable", anchorStationNameMsg(anchor.getStation())));
                }
            }
            // Atomic first-wins claim into byBlock (the generalized occupancy map).
            UUID prior = byBlock.putIfAbsent(blockKey, playerUuid);
            if (prior != null && !prior.equals(playerUuid)) {
                releaseClaimed(claimed, playerUuid);
                return AnchorResolution.deny("ui.station.anchor_busy", RpgMsg.tr("ui.station.anchor_busy",
                        anchorStationNameMsg(anchor.getStation())));
            }
            claimed.add(blockKey);
            resolved.put(normAnchorId(anchorId), blockKey);
        }
        return AnchorResolution.ok(resolved);
    }

    /** Releases anchor blockKeys claimed so far into {@link #byBlock} for THIS player (a mid-resolution deny rollback). */
    private void releaseClaimed(@Nonnull List<String> claimed, @Nonnull UUID playerUuid) {
        for (String key : claimed) {
            byBlock.remove(key, playerUuid);
        }
    }

    /** The lowercased anchor ids any {@code Walk} step in {@code steps} targets ({@code "Self"} excluded - always reachable). */
    @Nonnull
    private static java.util.Set<String> walkTargetAnchorIds(@Nullable List<StationStep> steps) {
        java.util.Set<String> out = new java.util.HashSet<>();
        if (steps == null) {
            return out;
        }
        for (StationStep step : steps) {
            StationStep.Walk walk = step != null ? step.getWalk() : null;
            String to = walk != null ? walk.getTo() : null;
            if (to != null && !to.isBlank() && !ActionDef.Anchor.RESERVED_SELF.equalsIgnoreCase(to)) {
                out.add(to.toLowerCase(java.util.Locale.ROOT));
            }
        }
        return out;
    }

    /**
     * The blockKey a step's {@code At}/{@code Walk.To} anchor id resolves to for THIS session
     * (design 2.2's custody-at-anchor + walk-target lookup): the reserved {@code "Self"} (or a
     * null/blank id) is the primary block; any other id reads {@link StationSession#anchorBlocks}.
     * Returns {@code null} for an unresolved anchor id (an engine guard - the validator already
     * warned; the handler denies gracefully).
     */
    @Nullable
    static String anchorBlockKeyFor(@Nonnull StationSession s, @Nullable String anchorId) {
        if (anchorId == null || anchorId.isBlank() || ActionDef.Anchor.RESERVED_SELF.equalsIgnoreCase(anchorId)) {
            return s.blockKey;
        }
        return s.anchorBlocks.get(normAnchorId(anchorId));
    }

    /**
     * The ONE anchor-id case rule (review minor: validator/runtime case divergence): anchor ids are
     * matched LOWERCASE everywhere. The validator already lowercases both the declared keys and the
     * step {@code At}/{@code Walk.To} references, so the runtime {@link StationSession#anchorBlocks}
     * map is keyed AND queried lowercase - an author declaring anchor {@code "Fire"} but referencing
     * {@code At:"fire"} passes validation and now resolves at runtime too, instead of a silent
     * {@code null} -> {@code PATH_BLOCKED}/{@code STEP_FAILED}.
     */
    @Nonnull
    private static String normAnchorId(@Nonnull String anchorId) {
        return anchorId.toLowerCase(java.util.Locale.ROOT);
    }

    /** The live custody claim at a step's {@code At} anchor (or the primary block for {@code "Self"}/absent). */
    @Nullable
    StationCustodyClaim custodyClaimForAnchor(@Nonnull StationSession s, @Nullable String anchorId) {
        return custodyClaimFor(s, anchorBlockKeyFor(s, anchorId));
    }

    /**
     * {@code Produce.To:"Custody"} execution (scope-2 wave 3, design 2.2): stores {@code quantity}
     * of {@code itemId} into the {@code socketId} pile of the custody claim at the step's
     * {@code At} anchor block (the primary block for {@code "Self"}), creating the claim when
     * absent. The receiving pile is OWNED BY THE SESSION'S WORKER (a produce pile belongs to
     * whoever did the work; topping up an existing pile leaves its owner alone), and the
     * placed-as-entity display spawns from the SOCKET's own {@code Display} group - resolved off
     * the ANCHOR station's custody when it carries one for that socket, else the running
     * action's. Returns {@code true} when the produce landed.
     */
    boolean produceIntoCustody(@Nonnull StationSession s, @Nonnull CommandBuffer<EntityStore> commandBuffer,
            @Nullable String anchorId, @Nonnull String socketId, @Nonnull String itemId, int quantity) {
        String blockKey = anchorBlockKeyFor(s, anchorId);
        if (blockKey == null || itemId.isBlank() || quantity <= 0) {
            return false;
        }
        int[] coords = anchorCoords(s, anchorId, blockKey);
        if (coords == null) {
            return false;
        }
        World world = sessionWorld(s);
        StationCustodyClaim claim = custodyClaimAt(world, coords[0], coords[1], coords[2]);
        if (claim == null) {
            claim = ensureClaimAt(world, s.playerUuid, s.stationId, s.actionId,
                    coords[0], coords[1], coords[2]);
            if (claim == null) {
                return false;
            }
        }
        claim.addTo(socketId, s.playerUuid, itemId, quantity);
        claim.markDirty();
        // Unattended (decision 90): a produce landing in custody is a stash write too - index the
        // block when ITS committed action is unattended-capable (the claim's, not necessarily the
        // running session's - a program can produce into another station's anchor).
        registerUnattendedIfCapable(blockKey, claim);
        // Display spawn: the SOCKET's own Display, from the anchor station's custody when it
        // carries one for this socket, else the running action's (design 2.2). Only when that
        // socket has no live display yet.
        Custody displayCustody = anchorCustody(s, anchorId,
                c -> socketDisplayOf(c, socketId) != null, true);
        spawnDisplayIfAbsent(blockKey, socketId,
                displayCustody != null ? socketDisplayOf(displayCustody, socketId) : null,
                claim, itemId, commandBuffer, coords[0], coords[1], coords[2]);
        return true;
    }

    /**
     * The api's output-produced funnel: fires ONE {@code StationOutputProducedEvent} for a batch
     * that landed in the worker's hands, resolving where it landed - the {@code anchorId} custody
     * anchor's block for a placed-custody produce ({@code socketId} names the receiving pile), the
     * session's own primary block for anything else ({@code anchorId} and {@code socketId} null).
     * Two callers: {@code StationStepHandlers.producePhase} for a committed produce phase, and
     * {@link #applyGrantResult} for a committed grant pass (always the primary block, never a
     * socket). A batch nothing landed from fires nothing; a session whose live handles are already
     * gone (teardown racing the phase) skips silently rather than reporting a moment nobody owns.
     *
     * <p>Static on purpose: it reads only the session's own fields and the static anchor helpers,
     * so the static grant pass reaches it without a service instance.
     */
    static void fireOutputProduced(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nullable String anchorId, @Nullable String socketId, @Nonnull List<ItemStack> outputs) {
        try {
            if (outputs.isEmpty() || s.ref == null || s.playerRef == null || s.playerUuid == null) {
                return;
            }
            UUID worldUuid = s.playerRef.getWorldUuid();
            if (worldUuid == null) {
                return;
            }
            String blockKey = anchorBlockKeyFor(s, anchorId);
            int[] coords = blockKey != null ? anchorCoords(s, anchorId, blockKey) : null;
            int x = coords != null ? coords[0] : s.blockX;
            int y = coords != null ? coords[1] : s.blockY;
            int z = coords != null ? coords[2] : s.blockZ;
            StationEvents.fireOutputProduced(store, s.playerRef, s.ref, s.playerUuid, worldUuid,
                    x, y, z, s.stationId, s.actionId, socketId, outputs);
        } catch (Throwable t) {
            Log.fine("STATION output-produced event skipped for '" + s.stationId + "': " + t.getMessage());
        }
    }

    /** The {@code Display} group the custody's socket of this id carries, or null (an unknown socket renders nothing). */
    @Nullable
    private static Custody.Display socketDisplayOf(@Nonnull Custody custody, @Nonnull String socketId) {
        for (Custody.ResolvedSocket socket : custody.effectiveSockets()) {
            if (socket.id().equalsIgnoreCase(socketId)) {
                return socket.display();
            }
        }
        return null;
    }

    /** The effective {@code Share.Reclaim} of the custody's socket of this id; an unknown socket stays owner-only. */
    private static boolean socketShareReclaim(@Nonnull Custody custody, @Nonnull String socketId) {
        for (Custody.ResolvedSocket socket : custody.effectiveSockets()) {
            if (socket.id().equalsIgnoreCase(socketId)) {
                return socket.shareReclaim();
            }
        }
        return false;
    }

    /**
     * The {@code Custody} group governing an anchor, for whichever nested group the caller needs:
     * for a named anchor, the ANCHOR station's own FIRST AUTHORED action's Custody (its own
     * {@code Display}/{@code States} knobs) when that Custody actually CARRIES the wanted group,
     * else the running action's Custody (always, for the reserved {@code "Self"}). The first
     * authored action is the anchor station's own primary job, which is the one whose block
     * vocabulary a visiting program should honour. A best-effort lookup - a missing/unknown anchor
     * station falls back to the running action's Custody.
     *
     * <p>{@code carriesGroup} is the per-caller "does the anchor's own Custody answer this
     * question" predicate ({@code c -> c.getDisplay() != null} for the placed-as-entity visual,
     * {@code c -> c.getStates() != null} for the block-state flips) - ONE resolution rule shared by
     * both readers instead of two near-identical walks.
     *
     * <p>{@code allowRunningFallback} splits the two reader families (adversarial-verify F1): the
     * DISPLAY reader passes {@code true} - the running action's Display knobs are a sensible
     * fallback visual for a produced item at a bare anchor. The STATES readers pass {@code false} -
     * a block's state VOCABULARY belongs to its OWN station, never the running one's, so a remote
     * anchor whose station authors no {@code Custody.States} is simply never flipped (writing the
     * running action's state names there would clobber a foreign block's state with a
     * near-universally-resolvable name like {@code "Default"}). The {@code "Self"} branch is
     * unconditional either way: the primary block's vocabulary IS the running action's.
     */
    @Nullable
    private Custody anchorCustody(@Nonnull StationSession s, @Nullable String anchorId,
            @Nonnull Predicate<Custody> carriesGroup, boolean allowRunningFallback) {
        if (anchorId == null || ActionDef.Anchor.RESERVED_SELF.equalsIgnoreCase(anchorId)) {
            return runningActionCustody(s);
        }
        String blockKey = s.anchorBlocks.get(normAnchorId(anchorId));
        String anchorStationId = blockKey != null ? knownStationBlocks.get(blockKey) : null;
        if (anchorStationId != null) {
            StationAsset anchorAsset = StationCatalog.getInstance().getStation(anchorStationId);
            String anchorActionId = anchorAsset != null ? ActionResolver.firstActionId(anchorAsset) : null;
            if (anchorActionId != null) {
                Custody custody = ActionResolver.resolve(anchorAsset, anchorActionId).getCustody();
                if (custody != null && carriesGroup.test(custody)) {
                    return custody;
                }
            }
        }
        return allowRunningFallback ? runningActionCustody(s) : null;
    }

    /** The {@code Custody} group of the action this session is actually running (the {@code "Self"} answer). */
    @Nullable
    private static Custody runningActionCustody(@Nonnull StationSession s) {
        StationAsset asset = StationCatalog.getInstance().getStation(s.stationId);
        return asset != null && s.actionId != null ? ActionResolver.resolve(asset, s.actionId).getCustody() : null;
    }

    /**
     * This session's {@code Target:{Action}} extension identity (adversarial-verify F4): the ONE
     * {@link ActionResolver#actionTargetId} rule, resolved off the live catalog. {@code null} =
     * the implicit action of a no-{@code Actions} station (Action-targeted payloads deliberately
     * never reach it - the Station target is its addressing route).
     */
    @Nullable
    private static String actionTargetIdFor(@Nonnull StationSession s, @Nonnull String actionId) {
        StationAsset asset = StationCatalog.getInstance().getStation(s.stationId);
        return asset != null ? ActionResolver.actionTargetId(asset, actionId) : null;
    }

    /**
     * The world coordinates an anchor id resolves to for THIS session: the reserved {@code "Self"}
     * (or a null/blank id) is the primary station block, any other id parses the already-resolved
     * {@code blockKey}. The ONE derivation every anchor-addressed call site shares
     * ({@code Produce.To:Custody}, the Working flip, the walk target) - {@code null} when the key is
     * unparseable.
     */
    @Nullable
    private static int[] anchorCoords(@Nonnull StationSession s, @Nullable String anchorId,
            @Nonnull String blockKey) {
        if (anchorId == null || anchorId.isBlank() || ActionDef.Anchor.RESERVED_SELF.equalsIgnoreCase(anchorId)) {
            return new int[] {s.blockX, s.blockY, s.blockZ};
        }
        return StationAnchors.parseCoords(blockKey);
    }

    /**
     * Releases every ANCHOR block this session claimed (design 2.6, {@code stop()}'s teardown):
     * clears the {@link #byBlock} occupancy for each non-{@code Self} anchor and, on a hand-back
     * stop ({@code returnsCustody} - see {@link #custodyReturnsAtStop}), returns any custody
     * standing at that anchor to the owner (else drops it at the block) and resets that anchor's
     * own {@code Custody.States} block state back to Empty. A leave-it stop releases only the
     * occupancy: the anchor's stash stays in the world with its Loaded look, honest for materials
     * still standing there. Skips {@code Self} (the primary block's own claim + custody are
     * handled by the existing {@code stop()} paths).
     */
    private void releaseAnchorClaims(@Nonnull StationSession s, @Nullable CommandBuffer<EntityStore> commandBuffer,
            boolean returnsCustody) {
        if (s.anchorBlocks.isEmpty()) {
            return;
        }
        Store<EntityStore> ownerStore = null;
        if (s.ref != null && s.ref.isValid()) {
            try {
                ownerStore = s.ref.getStore();
            } catch (Throwable ignored) {
                ownerStore = null;
            }
        }
        World world = sessionWorld(s);
        for (Map.Entry<String, String> e : s.anchorBlocks.entrySet()) {
            String anchorId = e.getKey();
            String blockKey = e.getValue();
            if (ActionDef.Anchor.RESERVED_SELF.equalsIgnoreCase(anchorId) || blockKey.equals(s.blockKey)) {
                continue;
            }
            byBlock.remove(blockKey, s.playerUuid);
            if (!returnsCustody || world == null) {
                continue;
            }
            int[] coords = anchorCoords(s, anchorId, blockKey);
            if (coords == null) {
                continue;
            }
            StationCustodyClaim claim = custodyClaimAt(world, coords[0], coords[1], coords[2]);
            if (claim != null && claim.ownerId.equals(s.playerUuid)) {
                String windowedSocket = claim.donenessWindowStart() != null
                        ? claim.donenessWindowSocketId() : null;
                if (windowedSocket == null) {
                    // The whole-claim hand-back is a gather of every pile: accrued unattended
                    // cycles pay out to the stopping player first (decision 90).
                    grantAccruedAtGather(world, claim, claim.pileIds(), ownerStore, s.ref,
                            s.playerRef, commandBuffer);
                    removeOrDemoteStashAt(world, coords[0], coords[1], coords[2]);
                    despawnDisplay(blockKey, commandBuffer);
                    giveClaimToOwner(commandBuffer, ownerStore, s.ref, claim,
                            claim.blockX, claim.blockY, claim.blockZ);
                } else {
                    // Doneness (the D38 window case, anchor form): the pile under the OPEN ready
                    // window stays standing with its window running; every OTHER pile this player
                    // owns hands back exactly as before.
                    List<String> handedBack = pilesToHandBack(claim, s.playerUuid);
                    grantAccruedAtGather(world, claim, handedBack, ownerStore, s.ref,
                            s.playerRef, commandBuffer);
                    List<ItemStack> stacks = new ArrayList<>();
                    for (String socketId : handedBack) {
                        stacks.addAll(claim.toItemStacks(socketId));
                        claim.removePile(socketId);
                        despawnDisplay(blockKey, socketId, commandBuffer);
                    }
                    claim.markDirty();
                    handBackToOwner(commandBuffer, ownerStore, s.ref, stacks,
                            claim.blockX, claim.blockY, claim.blockZ);
                }
            }
            // Anchor block-state reset, mirroring the flip returnCustody already does for the
            // PRIMARY block: a program can hand an anchor its Loaded look and then harvest it
            // empty several steps later, stranding a "has input" hint over nothing. Deliberately
            // NOT gated on this session having owned a claim here, but skipped when a FOREIGN
            // claim still stands (never reset someone else's Loaded look) and when the anchor
            // authors no States at all.
            if (custodyClaimAt(world, coords[0], coords[1], coords[2]) != null) {
                continue;
            }
            Custody anchorStates = anchorCustody(s, anchorId, c -> c.getStates() != null, false);
            if (anchorStates == null) {
                continue;
            }
            flipCustodyState(world, coords[0], coords[1], coords[2], anchorStates, false);
        }
    }

    /**
     * Refunds the in-flight iteration's consumed inputs (design 2.5/M1, {@code stop()}'s teardown),
     * each half to where it CAME FROM. The custody half
     * ({@link StationSession#iterationConsumedCustody}) goes back INTO each originating pile
     * (never merged, never handed to the consuming player - a shared session may have drained a
     * pile it does not own, and the pile's owner keeps their material); a pile whose claim can no
     * longer be resolved (the block broke mid-iteration) degrades to the player hand-back so the
     * items are never lost. The inventory half ({@link StationSession#iterationConsumed}) grants
     * back to the player through the shared {@link #handBackToOwner} engine (hotbar-first,
     * drop-at-block on overflow, the same tick-safe {@code commandBuffer} contract). Both clear;
     * both are empty at every completed-cycle boundary (each committed produce AND each completed
     * program cycle clears the ledger), so an orderly stop between cycles refunds NOTHING -
     * refund and custody-return stay mutually exclusive per iteration. The ledger's HOOK half
     * ({@link StationSession#iterationConsumedInputs}) is dropped unreported: a consumption handed
     * back never reaches the input-consumed hook.
     */
    private void refundIterationLedger(@Nonnull StationSession s,
            @Nullable CommandBuffer<EntityStore> commandBuffer) {
        s.iterationConsumedInputs.clear();
        if (s.iterationConsumed.isEmpty() && s.iterationConsumedCustody.isEmpty()
                && s.iterationConsumedUnique.isEmpty() && s.iterationConsumedHeap.isEmpty()) {
            return;
        }
        Store<EntityStore> ownerStore = null;
        if (s.ref != null && s.ref.isValid()) {
            try {
                ownerStore = s.ref.getStore();
            } catch (Throwable ignored) {
                ownerStore = null;
            }
        }
        List<ItemStack> refund = new ArrayList<>(s.iterationConsumed.size());
        // Custody-drained inputs return to their ORIGINATING piles; an unresolvable pile's items
        // fold into the player hand-back below instead of vanishing.
        World world = sessionWorld(s);
        for (Map.Entry<String, Map<String, Integer>> pileEntry : s.iterationConsumedCustody.entrySet()) {
            String blockKey = StationCustodyRetrieval.blockKeyOf(pileEntry.getKey());
            String socketId = StationCustodyRetrieval.socketIdOf(pileEntry.getKey());
            StationCustodyClaim claim = custodyClaimAt(world, blockKey);
            // The REAL piece a single-item socket gave up rides its own ledger half: it goes back
            // onto its pile as the metadata-bearing unique stack beside the count, or, when the
            // pile can no longer be resolved, into the player's hands AS ITSELF rather than as a
            // bare fresh stack of its id.
            ItemStack unique = s.iterationConsumedUnique.get(pileEntry.getKey());
            List<ItemStack> heapPieces = s.iterationConsumedHeap.getOrDefault(pileEntry.getKey(), List.of());
            Map<String, Integer> counts = StationCustodyLedger.countsBesidePieces(
                    StationCustodyLedger.countsBesideUnique(pileEntry.getValue(), unique), heapPieces);
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                if (e.getKey() == null || e.getValue() == null || e.getValue() <= 0) {
                    continue;
                }
                if (claim != null) {
                    // adder null: a refund restores contents, it never re-owns the pile.
                    claim.addTo(socketId, null, e.getKey(), e.getValue());
                } else {
                    refund.add(new ItemStack(e.getKey(), e.getValue()));
                }
            }
            if (unique != null) {
                if (claim != null) {
                    claim.addTo(socketId, null, unique.getItemId(), unique.getQuantity());
                    claim.setUniqueStack(socketId, unique);
                } else {
                    refund.add(unique);
                }
            }
            // A heap's further real stacks the iteration consumed go back beside the first piece as themselves (the
            // unique stack first, so each counts), or into the player's hands as themselves when the pile is gone.
            for (ItemStack piece : heapPieces) {
                if (claim != null) {
                    claim.addTo(socketId, null, piece.getItemId(), piece.getQuantity());
                    claim.addHeapStack(socketId, piece);
                } else {
                    refund.add(piece);
                }
            }
            if (claim != null) {
                claim.markDirty();
            }
        }
        s.iterationConsumedCustody.clear();
        s.iterationConsumedUnique.clear();
        s.iterationConsumedHeap.clear();
        for (Map.Entry<String, Integer> e : s.iterationConsumed.entrySet()) {
            if (e.getKey() == null || e.getValue() == null || e.getValue() <= 0) {
                continue;
            }
            refund.add(new ItemStack(e.getKey(), e.getValue()));
        }
        handBackToOwner(commandBuffer, ownerStore, s.ref, refund, s.blockX, s.blockY, s.blockZ);
        s.iterationConsumed.clear();
    }

    /**
     * Resolves the target anchor's block-centre column point (scope-2 wave 3, design 2.3): the reserved
     * {@code "Self"}/null anchor targets the primary block, any other id reads
     * {@link StationSession#anchorBlocks}. Returns the block-centred column point (the walk goal), or
     * {@code null} when the anchor is unresolved (the handler maps a null to a graceful
     * {@link StopReason#PATH_BLOCKED} stop). The actual PATH SOLVE now lives behind the performer
     * seam (decision 55, F2): {@code StationPerformer.walkTo} takes this target and re-solves the
     * bounded-A* path from the puppet's own current position under the hood (the Holder backend
     * still uses {@code PuppetNav}, byte-parity), so this method no longer reads the puppet or solves
     * a path itself. WORLD-THREAD ONLY.
     */
    @Nullable
    Vector3d resolveWalkTarget(@Nonnull StationSession s, @Nullable String targetAnchorId) {
        if (s.ref == null || !s.ref.isValid()) {
            return null;
        }
        String blockKey = anchorBlockKeyFor(s, targetAnchorId);
        if (blockKey == null) {
            return null;
        }
        int[] coords = anchorCoords(s, targetAnchorId, blockKey);
        if (coords == null) {
            return null;
        }
        return new Vector3d(coords[0] + 0.5, coords[1] + 1.0, coords[2] + 0.5);
    }

    // ==================== Iteration refund ledger recorders (design 2.5/M1) ====================

    /** Records a REAL exact-item consume into the iteration refund ledger. */
    static void recordIterationConsumedItem(@Nonnull StationSession s, @Nonnull String itemId, int quantity) {
        if (quantity > 0) {
            s.iterationConsumed.merge(itemId, quantity, Integer::sum);
        }
    }

    /** Records the REAL drained ids of a {@code ResourceTypeId} inventory consume into the iteration ledger. */
    static void recordIterationConsumedResource(@Nonnull StationSession s, @Nullable ResourceTransaction tx,
            @Nonnull String resourceTypeId) {
        List<ConsumedSlot> slots = new ArrayList<>();
        if (tx != null) {
            for (ResourceSlotTransaction slotTx : tx.getList()) {
                if (slotTx != null && slotTx.succeeded() && slotTx.getConsumed() > 0) {
                    ItemStack before = slotTx.getSlotBefore();
                    slots.add(new ConsumedSlot(before != null ? before.getItemId() : null, slotTx.getConsumed()));
                }
            }
        }
        tallyConsumedResource(s.iterationConsumed, slots, resourceTypeId);
    }

    /** Records a custody drain's REAL drained ids into the iteration ledger. */
    static void recordIterationConsumedMap(@Nonnull StationSession s, @Nonnull Map<String, Integer> realIds) {
        for (Map.Entry<String, Integer> e : realIds.entrySet()) {
            if (e.getKey() != null && e.getValue() != null && e.getValue() > 0) {
                s.iterationConsumed.merge(e.getKey(), e.getValue(), Integer::sum);
            }
        }
    }

    /**
     * The M1 single rule (design 2.5, extended for review minor m1): ANY committed produce - a
     * {@code Produce.To:"Custody"} OR a {@code Produce.To:"Inventory"} - clears the ENTIRE current
     * iteration's REFUND ledger, every half (the inventory-sourced map, the per-pile custody map
     * and the unique-stack map). The consumed inputs BECAME the produced output (handed back by
     * {@code returnCustody} for a custody produce, already in the player's inventory for an
     * inventory produce), so refund and the committed output stay mutually exclusive per
     * iteration. Without the inventory case a {@code Consume + Produce(To:Inventory) + Duration}
     * step stopped mid-{@code Duration} would refund the consumed inputs while the produced item is
     * already in the inventory - a double-grant. A completed program pass and a committed
     * conversion clear the same halves. Reached through {@link #commitIterationLedger}, which takes
     * the hook half in the same commit; a production commit point calls {@link #commitIteration}.
     */
    static void clearIterationLedgerOnCommittedProduce(@Nonnull StationSession s) {
        s.iterationConsumed.clear();
        s.iterationConsumedCustody.clear();
        s.iterationConsumedUnique.clear();
        s.iterationConsumedHeap.clear();
    }

    /**
     * Records the REAL metadata-bearing stack a custody consume took out of a single-item socket
     * into the unique half of the refund ledger, keyed by originating pile like the count half.
     */
    static void recordIterationConsumedUnique(@Nonnull StationSession s, @Nonnull String blockKey,
            @Nonnull String socketId, @Nullable ItemStack unique) {
        if (unique != null) {
            s.iterationConsumedUnique.put(StationCustodyRetrieval.displayKey(blockKey, socketId), unique);
        }
    }

    /**
     * Records the further real stacks of a heap a custody consume took ({@code Work.Heap},
     * {@link StationCustodyClaim#takeHeapDrained}) into the heap half of the refund ledger, keyed by
     * originating pile like the unique half, in pile order. Nothing for a drain that took none.
     */
    static void recordIterationConsumedHeap(@Nonnull StationSession s, @Nonnull String blockKey,
            @Nonnull String socketId, @Nonnull List<ItemStack> heapTaken) {
        if (!heapTaken.isEmpty()) {
            s.iterationConsumedHeap.computeIfAbsent(StationCustodyRetrieval.displayKey(blockKey, socketId),
                    k -> new ArrayList<>()).addAll(heapTaken);
        }
    }

    /**
     * Records a custody drain into the CUSTODY half of the iteration refund ledger, keyed by the
     * ORIGINATING pile ({@code blockKey} + {@code socketId}): an interrupted iteration refunds
     * these back INTO that pile, never to the consuming player and never merged into another pile
     * - a shared session may legitimately have consumed from a pile it does not own.
     */
    static void recordIterationConsumedCustody(@Nonnull StationSession s, @Nonnull String blockKey,
            @Nonnull String socketId, @Nonnull Map<String, Integer> realIds) {
        if (realIds.isEmpty()) {
            return;
        }
        Map<String, Integer> pileLedger = s.iterationConsumedCustody.computeIfAbsent(
                StationCustodyRetrieval.displayKey(blockKey, socketId), k -> new LinkedHashMap<>());
        for (Map.Entry<String, Integer> e : realIds.entrySet()) {
            if (e.getKey() != null && e.getValue() != null && e.getValue() > 0) {
                pileLedger.merge(e.getKey(), e.getValue(), Integer::sum);
            }
        }
    }

    /**
     * Routes one candidate stack through the socket placement router
     * ({@link StationCustody#routePlacement}): the FIRST Item socket, in authored order, that
     * accepts the material, passes its pile's family lock + ownership/share rule, and has room.
     * Acceptance per socket is the socket's own {@code Match} when authored, else ANY of the
     * RESOLVED action's {@code Recipe.Conversions} inputs (the sawmill's "logs by ResourceTypeId
     * family" - zero extra authoring; a socket-less action with no {@code Recipe} must author an
     * explicit {@link Custody#getInput()} instead, which IS the degenerate socket's match).
     */
    @Nonnull
    private static StationCustody.PlacementRoute routeStack(@Nonnull List<Custody.ResolvedSocket> sockets,
            @Nullable StationCustodyClaim claim, @Nonnull UUID playerUuid, @Nonnull Custody custody,
            @Nonnull StationAsset asset, @Nonnull ActionResolver.ResolvedAction action,
            @Nullable ItemStack held, @Nonnull StationCustodyHeap.Allowance heap) {
        if (held == null || held.isEmpty()) {
            return new StationCustody.PlacementRoute(null, 0, null);
        }
        String heldItemId = held.getItemId();
        String[] heldResourceTypeIds = liveResourceTypeIdsOf(heldItemId);
        Map<String, String[]> heldTags = liveRawTagsOf(heldItemId);
        String heldFunction = liveFunctionOf(heldItemId);
        String heldQuality = liveQualityOf(held);
        // The server-wide protect-list is the first word on any placement: a piece any file in
        // scope here protects is refused before any socket is offered it, with its own reason.
        if (ProtectListCatalog.getInstance().protects(asset.getId(), action.getActionId(), heldItemId,
                heldResourceTypeIds, heldTags, heldFunction, heldQuality)) {
            return new StationCustody.PlacementRoute(null, 0, StationCustody.PlacementDenial.PROTECTED);
        }
        StationCustody.PlacementRoute route = StationCustody.routePlacement(sockets, claim, playerUuid, heldItemId,
                held.getQuantity(), heldResourceTypeIds, custody.effectiveMaxQuantity(),
                socket -> socketAcceptsInput(socket, asset, action, held, heldItemId, heldResourceTypeIds,
                        heldTags, heldFunction, heldQuality),
                StationService::liveResourceTypeIdsOf, heap, ItemReadings.quality(held));
        // A material no socket took because a socket's Except hole refused it is PROTECTED, not
        // merely the wrong input: the station would have taken it but for the hole, and the player
        // is told so.
        if (!route.placed() && route.denial() == StationCustody.PlacementDenial.WRONG_INPUT
                && anySocketExceptRefuses(sockets, heldItemId, heldResourceTypeIds, heldTags, heldFunction,
                        heldQuality)) {
            return new StationCustody.PlacementRoute(null, 0, StationCustody.PlacementDenial.PROTECTED);
        }
        return route;
    }

    /** Whether any Item socket's matcher carves a hole the material falls into ({@link StationCustody#exceptRefuses}). */
    private static boolean anySocketExceptRefuses(@Nonnull List<Custody.ResolvedSocket> sockets,
            @Nullable String heldItemId, @Nullable String[] heldResourceTypeIds,
            @Nullable Map<String, String[]> heldTags, @Nullable String heldFunction, @Nullable String heldQuality) {
        for (Custody.ResolvedSocket socket : sockets) {
            if (socket.itemRoute() && StationCustody.exceptRefuses(socket.match(), heldItemId, heldResourceTypeIds,
                    heldTags, heldFunction, heldQuality)) {
                return true;
            }
        }
        return false;
    }

    /**
     * One socket's acceptance: its own {@code Match} when it authors ROUTES (an explicit
     * {@code Custody.Input} arrives here as the degenerate socket's match), under the shared
     * matcher's ONE rule ({@link StationCustody#accepts}: a route set takes what a route matches,
     * minus the {@code Except} holes); else the DERIVED acceptance, the action's conversion inputs
     * and its fallback routes, with a route-less matcher's {@code Except} holes carved out of it
     * (an {@code Input} that authors only {@code Except} NARROWS what the station derives, never
     * turns it into everything but the hole). A COUNT pile (capacity above one) additionally
     * refuses a stack carrying per-instance data ({@link StationCustody#carriesInstanceData}: a
     * tool that tracks wear, a stack with metadata, a stack given a quality other than its item's),
     * since a pile keeps ids and counts only and
     * would hand it back as a bare fresh stack; a SINGLE-item socket keeps the real stack, so it
     * asks the metadata guard instead ({@link StationMetadataGuard#accepts}) wherever every action
     * at the station that reads it would consume the piece ({@link #consumedByEveryReader}).
     */
    private static boolean socketAcceptsInput(@Nonnull Custody.ResolvedSocket socket, @Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, @Nullable ItemStack held, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags,
            @Nullable String heldFunction, @Nullable String heldQuality) {
        StationAsset.Recipe recipe = action.getRecipe();
        return socketAccepts(socket, () -> StationCustody.carriesInstanceData(held),
                () -> StationMetadataGuard.accepts(held),
                () -> consumedByEveryReader(asset, socket.id()),
                () -> allConversionsFor(asset, action),
                () -> recipe != null && fallbackAccepts(recipe.getFallback(), held, heldItemId,
                        heldResourceTypeIds, heldTags, heldFunction, heldQuality),
                heldItemId, heldResourceTypeIds, heldTags, heldFunction, heldQuality);
    }

    /**
     * PURE, the decision {@link #socketAcceptsInput} makes once the live reads are wired in: the
     * held stack's per-instance data ({@code carriesInstanceData}), the action's rows
     * ({@code derivedRows}) and whether a fallback route would take the piece
     * ({@code fallbackTakes}), each asked only when the decision reaches it. A socket whose matcher
     * authors ROUTES takes what {@link StationCustody#accepts} says; a route-less matcher's holes
     * are carved out of the DERIVED acceptance (the rows, then the fallback routes), so an Input
     * that authors only {@code Except} narrows what the station derives; a bare catch-all takes
     * everything; and a count pile refuses a stack carrying per-instance data first. A SINGLE-item
     * socket first asks {@code metadataGuardAccepts} (the held stack under
     * {@link StationMetadataGuard#accepts}) whenever {@code consumedByEveryReader} says every action
     * at the station that reads the socket would consume the piece: a piece the guard refuses is
     * then refused at placement, whatever the matcher (explicit routes, a bare catch-all, or the
     * derived rows), since no path could ever spend it
     * ({@link StationMetadataGuard#consumesRefusedPiece}). Where some action reads the socket and
     * keeps the piece (a {@code Stamp}), the socket takes it and the consuming paths refuse it on
     * their own. A count pile already refuses any stack carrying metadata, so the guard never
     * reaches one.
     */
    static boolean socketAccepts(@Nonnull Custody.ResolvedSocket socket,
            @Nonnull BooleanSupplier carriesInstanceData,
            @Nonnull BooleanSupplier metadataGuardAccepts,
            @Nonnull BooleanSupplier consumedByEveryReader,
            @Nonnull Supplier<StationAsset.Conversion[]> derivedRows,
            @Nonnull BooleanSupplier fallbackTakes, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags,
            @Nullable String heldFunction, @Nullable String heldQuality) {
        if (socket.maxQuantity() > 1 && carriesInstanceData.getAsBoolean()) {
            return false;
        }
        if (socket.maxQuantity() <= 1 && !metadataGuardAccepts.getAsBoolean()
                && consumedByEveryReader.getAsBoolean()) {
            return false;
        }
        var matcher = socket.match();
        if (matcher != null && !matcher.isCatchAll()) {
            return StationCustody.accepts(matcher, heldItemId, heldResourceTypeIds, heldTags, heldFunction,
                    heldQuality);
        }
        if (StationCustody.exceptRefuses(matcher, heldItemId, heldResourceTypeIds, heldTags, heldFunction,
                heldQuality)) {
            return false;
        }
        if (matcher != null && !matcher.hasExcept()) {
            // A bare catch-all Input accepts everything, as it always has.
            return true;
        }
        StationAsset.Conversion[] conversions = derivedRows.get();
        if (conversions != null && conversions.length > 0
                && StationCustody.matchesAnyConversionInput(conversions, heldItemId, heldResourceTypeIds, heldTags)) {
            return true;
        }
        // A piece no row covers still places when a fallback route would take it - the routes are
        // built per piece at the beat, so acceptance asks the same question they will.
        return fallbackTakes.getAsBoolean();
    }

    /**
     * {@link #socketAccepts(Custody.ResolvedSocket, BooleanSupplier, BooleanSupplier, BooleanSupplier,
     * Supplier, BooleanSupplier, String, String[], Map, String, String)} at a station where every
     * action that reads the socket consumes the piece, the common shape.
     */
    static boolean socketAccepts(@Nonnull Custody.ResolvedSocket socket,
            @Nonnull BooleanSupplier carriesInstanceData,
            @Nonnull BooleanSupplier metadataGuardAccepts,
            @Nonnull Supplier<StationAsset.Conversion[]> derivedRows,
            @Nonnull BooleanSupplier fallbackTakes, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags,
            @Nullable String heldFunction, @Nullable String heldQuality) {
        return socketAccepts(socket, carriesInstanceData, metadataGuardAccepts, () -> true, derivedRows,
                fallbackTakes, heldItemId, heldResourceTypeIds, heldTags, heldFunction, heldQuality);
    }

    /**
     * {@link #socketAccepts(Custody.ResolvedSocket, BooleanSupplier, BooleanSupplier, BooleanSupplier,
     * Supplier, BooleanSupplier, String, String[], Map, String, String)} for a bare held stack: the
     * metadata guard accepts it and it carries no quality reading.
     */
    static boolean socketAccepts(@Nonnull Custody.ResolvedSocket socket,
            @Nonnull BooleanSupplier carriesInstanceData,
            @Nonnull Supplier<StationAsset.Conversion[]> derivedRows,
            @Nonnull BooleanSupplier fallbackTakes, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags,
            @Nullable String heldFunction) {
        return socketAccepts(socket, carriesInstanceData, () -> true, derivedRows, fallbackTakes, heldItemId,
                heldResourceTypeIds, heldTags, heldFunction, null);
    }

    /**
     * Does every action at {@code asset} that reads Item socket {@code socketId} consume its piece
     * ({@link StationMetadataGuard#consumedByEveryReader} over one
     * {@link StationMetadataGuard#socketUse} per action, each read off the RESOLVED action: its
     * custody's sockets, its queue knob, its rows, its fallback and the program it runs)? Asked
     * only when the metadata guard has refused the held piece at a single-item socket.
     */
    private static boolean consumedByEveryReader(@Nonnull StationAsset asset, @Nonnull String socketId) {
        List<StationMetadataGuard.SocketUse> uses = new ArrayList<>();
        for (String actionId : ActionResolver.actionIds(asset)) {
            ActionResolver.ResolvedAction reader = ActionResolver.resolve(asset, actionId);
            Custody custody = reader.getCustody();
            if (custody == null) {
                continue;
            }
            StationAsset.Recipe recipe = reader.getRecipe();
            StationAsset.Work work = reader.getWork();
            uses.add(StationMetadataGuard.socketUse(socketId, custody.effectiveSockets(),
                    work != null && work.effectiveQueue(), allConversionsFor(asset, reader),
                    recipe != null && recipe.getFallback() != null, effectiveProgramSteps(asset, reader)));
        }
        return StationMetadataGuard.consumedByEveryReader(uses);
    }

    /**
     * What one press's placement did: how many pieces moved into custody, and the socket they
     * went into (null when nothing moved). The placed-piece preview reads {@link #socket()}, so it
     * names the return of the socket the piece actually entered.
     */
    record PlacedPiece(int moved, @Nullable Custody.ResolvedSocket socket) {

        /** True when the press moved at least one piece into custody. */
        boolean placed() {
            return moved > 0;
        }
    }

    /**
     * PURE: which placement a press made once both routes have had their turn: the held route
     * when it moved anything, else the backpack scan when that moved anything, else nothing. The
     * socket always belongs to the route that moved, so a held route that was offered a socket
     * but moved nothing never lends that socket to a piece the scan placed elsewhere.
     */
    @Nonnull
    static PlacedPiece placedPiece(int heldMoved, @Nullable Custody.ResolvedSocket heldSocket, int foundMoved,
            @Nullable Custody.ResolvedSocket foundSocket) {
        if (heldMoved > 0) {
            return new PlacedPiece(heldMoved, heldSocket);
        }
        if (foundMoved > 0) {
            return new PlacedPiece(foundMoved, foundSocket);
        }
        return new PlacedPiece(0, null);
    }

    /**
     * PURE: what a press that placed nothing answers with, or null to fall through to the engage
     * gates. Only an EMPTY station refuses, and only when it cannot idle: a station already loaded
     * judges the held item as a tool from here on (its own work consumes what is placed, never
     * what is held), so a Protected denial there never locks a trophy tool's owner out of the
     * work, and an idle-capable station lets an empty-handed press practise.
     */
    @Nullable
    static String unplacedPressRefusal(boolean loadedBefore, boolean idleCapable, boolean authoredSockets,
            @Nullable StationCustody.PlacementDenial denial) {
        if (loadedBefore || idleCapable) {
            return null;
        }
        return placementDenyKey(authoredSockets, denial);
    }

    /**
     * The refusal key a placement that moved nothing toasts: socket-specific with authored
     * sockets, the classic generic line without. A PROTECTED denial keeps its own key whatever the
     * socket shape, so a one-socket table still tells the player the station will not take the
     * piece rather than that they hold nothing it works with.
     */
    @Nonnull
    static String placementDenyKey(boolean authoredSockets,
            @Nullable StationCustody.PlacementDenial denial) {
        if (denial == StationCustody.PlacementDenial.PROTECTED) {
            return "ui.station.protected";
        }
        if (!authoredSockets || denial == null) {
            return "ui.station.no_materials";
        }
        return switch (denial) {
            case PROTECTED -> "ui.station.protected";
            case NOT_SHARED -> "ui.station.not_shared";
            case FULL -> "ui.station.socket_full";
            case WRONG_INPUT -> "ui.station.socket_wrong_input";
        };
    }

    /**
     * The placed-piece preview ({@code Custody.Preview}): the row the station would run NOW for
     * the piece just placed into {@code socket} (the same selection a cycle or a Convert beat
     * makes: authored rows, derived rows, then the fallback routes, addressed to that socket),
     * toasted as what it gives back. An essence-only row says the piece gives nothing back on its
     * own; a piece no row runs for right now (no room in the bag, nothing matching) says nothing,
     * since there is nothing true to promise. Never throws.
     */
    private void previewPlacedReturn(@Nonnull Store<EntityStore> store, @Nonnull PlayerRef playerRef,
            @Nonnull Player player, @Nonnull StationAsset asset, @Nonnull ActionResolver.ResolvedAction action,
            @Nonnull World world, int blockX, int blockY, int blockZ, @Nullable Custody.ResolvedSocket socket) {
        try {
            StationCustodyClaim claim = custodyClaimAt(world, blockX, blockY, blockZ);
            if (claim == null) {
                return;
            }
            // The placer is who will work the piece: a fallback route they prefer, or their share, is what the
            // preview names, so it promises what their own ritual will give back.
            FactorLookup placer = fallbackAsksWorker(action.getRecipe())
                    ? pressLookup(store, playerRef, asset, action,
                            pieceInCustody(claim, action.getCustody() != null
                                    ? action.getCustody().effectiveSockets() : List.of(),
                                    socket != null ? socket.id() : null, null))
                    : null;
            ConversionCheck check = selectConversion(asset, action, player, claim, true, null,
                    socket != null ? socket.id() : null, placer);
            if (check.state != ConversionState.RUNNABLE || check.conversion == null) {
                return;
            }
            Message line = previewLine(check.conversion);
            if (line != null) {
                toast(playerRef, line);
            }
        } catch (Throwable t) {
            Log.fine("STATION placed-piece preview failed at '" + asset.getId() + "': " + t.getMessage());
        }
    }

    /**
     * The preview's line for one row: the essence-only shape names nothing back, any other row
     * lists its outputs as count and name in authored order; null for a row with nothing to say.
     */
    @Nullable
    static Message previewLine(@Nonnull StationAsset.Conversion conversion) {
        if (conversion.isEssenceOnly()) {
            return RpgMsg.tr("ui.station.preview.nothing_back");
        }
        Ingredient[] outputs = conversion.getOutput();
        if (outputs == null || outputs.length == 0) {
            return null;
        }
        List<Message> parts = new ArrayList<>();
        for (Ingredient out : outputs) {
            if (out == null || out.getItemId() == null || out.getItemId().isBlank()) {
                continue;
            }
            if (!parts.isEmpty()) {
                parts.add(Msg.raw(", "));
            }
            parts.add(Msg.num(out.effectiveQuantity()));
            parts.add(Msg.raw(" "));
            parts.add(itemNameMsg(out.getItemId()));
        }
        if (parts.isEmpty()) {
            return null;
        }
        return RpgMsg.tr("ui.station.preview.returns", Msg.cat(parts.toArray(new Message[0])));
    }

    /**
     * The first Item socket whose NON-EMPTY pile belongs to someone else without a {@code
     * Share.Use} grant - engaging would consume from a foreign pile, so the press denies (the
     * classic occupied rule, relaxed per socket). Null = every non-empty pile is usable.
     */
    @Nullable
    private static Custody.ResolvedSocket firstUseDeniedSocket(@Nullable StationCustodyClaim claim,
            @Nonnull List<Custody.ResolvedSocket> sockets, @Nonnull UUID playerUuid) {
        if (claim == null) {
            return null;
        }
        for (Custody.ResolvedSocket socket : sockets) {
            if (!socket.itemRoute()) {
                continue;
            }
            boolean pileEmpty = claim.isEmpty(socket.id());
            UUID owner = claim.pileOwner(socket.id());
            if (!StationCustody.canUse(socket.shareUse(), owner, pileEmpty, playerUuid)) {
                return socket;
            }
        }
        return null;
    }

    /**
     * The first {@code Required} socket the engage cannot satisfy: an Item socket with an empty
     * pile, or a Block socket whose world block is absent or does not match. Null = every
     * required socket is satisfied.
     */
    @Nullable
    private static Custody.ResolvedSocket firstRequiredSocketUnsatisfied(@Nullable World world,
            @Nonnull List<Custody.ResolvedSocket> sockets, @Nullable StationCustodyClaim claim,
            int blockX, int blockY, int blockZ) {
        for (Custody.ResolvedSocket socket : sockets) {
            if (!socket.required()) {
                continue;
            }
            if (socket.itemRoute()) {
                if (claim == null || claim.isEmpty(socket.id())) {
                    return socket;
                }
            } else if (!blockSocketSatisfied(world, blockX, blockY, blockZ, socket)) {
                return socket;
            }
        }
        return null;
    }

    /**
     * Does a Block socket's world block stand and match? Composes the socket's {@code At} offset
     * with the station block's own facing (the {@code Custody.Display} convention, quarter-turn
     * exact), reads the block there, normalizes a state variant onto its BASE item id, and
     * matches the socket's {@code Match} against that item's identity (id, resource families,
     * tags). Fail-CLOSED on an unreadable section or any throw: a required socket that cannot be
     * verified does not count as satisfied.
     */
    private static boolean blockSocketSatisfied(@Nullable World world, int blockX, int blockY, int blockZ,
            @Nonnull Custody.ResolvedSocket socket) {
        if (world == null) {
            return false;
        }
        try {
            Vec3i at = socket.blockAt();
            double yaw = StationBlockFacing.yawRadians(world, blockX, blockY, blockZ);
            int[] target = StationCustody.blockSocketTarget(blockX, blockY, blockZ,
                    at != null ? at.effectiveX() : 0, at != null ? at.effectiveY() : 0,
                    at != null ? at.effectiveZ() : 0, yaw);
            String rawId = BlockOps.blockItemIdAt(world.getChunkStore(), target[0], target[1], target[2]);
            String baseId = rawId != null ? BlockOps.baseItemIdOf(rawId) : null;
            return StationCustody.blockSocketMatches(baseId, socket.match(),
                    StationService::blockResourceTypeIdsOf, BlockOps::rawTagsOf);
        } catch (Throwable t) {
            Log.fine("STATION block-socket check failed at (" + blockX + ", " + blockY + ", " + blockZ
                    + "): " + t.getMessage());
            return false;
        }
    }

    /** {@link BlockOps#resourceTypeIdsOf} adapted to the matcher's array shape (null stays null-safe as empty). */
    @Nonnull
    private static String[] blockResourceTypeIdsOf(@Nonnull String blockItemId) {
        List<String> ids = BlockOps.resourceTypeIdsOf(blockItemId);
        return ids != null ? ids.toArray(String[]::new) : new String[0];
    }

    /**
     * Do EVERY {@code Required} Block-route socket's world blocks stand and match at the claim's
     * block - the unattended settle's analogue of the attended heartbeat's {@code SOCKET_LOST}
     * re-check. True when none exists.
     */
    private static boolean requiredBlockSocketsStand(@Nullable World world,
            @Nonnull StationCustodyClaim claim, @Nonnull List<Custody.ResolvedSocket> sockets) {
        for (Custody.ResolvedSocket socket : sockets) {
            if (socket.required() && socket.blockRoute()
                    && !blockSocketSatisfied(world, claim.blockX, claim.blockY, claim.blockZ, socket)) {
                return false;
            }
        }
        return true;
    }

    /** The {@code Required} Block-route sockets of a resolved socket list (the heartbeat's re-check set). */
    @Nonnull
    private static List<Custody.ResolvedSocket> requiredBlockSocketsOf(
            @Nonnull List<Custody.ResolvedSocket> sockets) {
        List<Custody.ResolvedSocket> out = new ArrayList<>();
        for (Custody.ResolvedSocket socket : sockets) {
            if (socket.required() && socket.blockRoute()) {
                out.add(socket);
            }
        }
        return out.isEmpty() ? List.of() : List.copyOf(out);
    }

    /**
     * May this presser COMMIT to the standing claim's own action (the "a loaded claim commits to
     * ITS action" rule)? The owner always may; a non-owner may only when the claim's action
     * authors sockets and every non-empty pile is usable by them ({@code Share.Use}) - the same
     * rule the engage gate enforces, answered early so a shared user's press resolves the
     * committed action instead of whatever they happen to hold.
     *
     * <p>A claim naming an action this station no longer has (a pack retired it, and its pile
     * stayed in a world) commits nobody, its owner included: the press selects the station's own
     * action again, so the pile is worked rather than stranded. Retrieval reads the claim as before.
     */
    private static boolean mayCommitToClaim(@Nonnull StationAsset asset, @Nonnull StationCustodyClaim claim,
            @Nonnull UUID playerUuid) {
        if (ActionResolver.findAction(asset, claim.actionId) == null) {
            return false;
        }
        if (claim.ownerId.equals(playerUuid)) {
            return true;
        }
        try {
            Custody custody = ActionResolver.resolve(asset, claim.actionId).getCustody();
            if (custody == null || !custody.hasAuthoredSockets()) {
                return false;
            }
            return firstUseDeniedSocket(claim, custody.effectiveSockets(), playerUuid) == null;
        } catch (Throwable t) {
            Log.fine("STATION claim-commit check failed: " + t.getMessage());
            return false;
        }
    }

    /**
     * One scanned inventory-fallback placement candidate (R3 fix - directive 5's held-else-
     * inventory ruling): the source container the match lives in, its slot within THAT
     * container, the matched stack itself, and the socket that accepted it.
     */
    private record InventoryMatch(@Nonnull ItemContainer container, short slot, @Nonnull ItemStack stack,
            @Nonnull Custody.ResolvedSocket socket) {
    }

    /**
     * R3 fix: when the player's held (active hotbar) stack does not satisfy any socket's
     * placement matcher, matching material sitting ELSEWHERE in the inventory (storage/backpack)
     * was previously invisible to placement - the station denied with the truthful-sounding but
     * misleading "no materials" toast even though the player was carrying the right item. Scans
     * the combined hotbar-storage-backpack view ({@link InventoryComponent#HOTBAR_STORAGE_BACKPACK},
     * the same priority order {@code Inventory}'s own combined accessors use) for the FIRST stack
     * any socket's routing accepts, skipping {@code skipSlot} (the already-tried held slot -
     * numerically identical to this combined view's own slot indices, since the hotbar container
     * is first in {@code HOTBAR_STORAGE_BACKPACK}). Returns {@code null} when nothing else
     * matches; never throws (an empty/unresolvable inventory just yields no match).
     */
    @Nullable
    private static InventoryMatch findFirstCustodyMatchInInventory(@Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull Custody custody,
            @Nonnull List<Custody.ResolvedSocket> sockets, @Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, short skipSlot,
            @Nullable StationCustodyClaim claim, @Nonnull UUID playerUuid,
            @Nonnull StationCustodyHeap.Allowance heap) {
        return findFirstCustodyMatchInInventory(store, ref, custody, sockets, asset, action, skipSlot, claim,
                playerUuid, heap, stack -> true);
    }

    // ==================== Work.Intake: a broken block's drops into the worker's piles ====================

    /** The farthest (in blocks, each axis) a pile may stand to take a break's drops, whatever an action's reading says. */
    private static final int INTAKE_SCAN_MAX = 64;

    /** The id the intake registers under with the library's drop receivers. */
    public static final String INTAKE_RECEIVER_ID = "rpgstations:intake";

    /** One pile that may take a break's drops: its claim, action and routing view, and its distance from the worker. */
    private record IntakeTarget(@Nonnull StationCustodyClaim claim, @Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, @Nonnull Custody custody,
            @Nonnull List<Custody.ResolvedSocket> sockets, double distanceSq) {
    }

    /**
     * Where a break's drops go for the worker, in this order: their linked pile ({@code Intake.Link}) when its chunk is
     * loaded, or its place in the world's saved queue ({@link StationIntakeQueue}) when it is not, or when the linked
     * station stands emptied (the queue's next pass starts a new load in it); then the loaded piles of theirs
     * {@code Within} reaches, nearest first, the linked pile never twice.
     */
    private record IntakePlan(@Nullable IntakeTarget linked, @Nullable LinkWait waiting,
            @Nonnull List<IntakeTarget> near) {

        static final IntakePlan NONE = new IntakePlan(null, null, List.of());

        boolean isEmpty() {
            return linked == null && waiting == null && near.isEmpty();
        }
    }

    /**
     * A linked pile whose chunk is not loaded: what it would take waits in {@code queue}, at most {@code max} items for
     * it ({@code Intake.Waits}, never past the custody's {@code MaxQuantity}). {@code tellKey} names the worker and pile
     * for the lines told once. {@code staging}: the pile's chunk is loaded and the station stands emptied, so what it
     * takes waits only until the queue's next pass starts a new load in it (up to the custody's {@code MaxQuantity},
     * with no line told for the wait).
     */
    private record LinkWait(@Nonnull StationIntakeQueue queue, int x, int y, int z, @Nonnull String stationId,
            @Nonnull String actionId, int max, @Nonnull String tellKey, boolean staging) {
    }

    /**
     * The library's drop receiver for {@code Work.Intake}: for a player's break it wants the block when their linked
     * pile, or a loaded pile of theirs in reach, would take the block's item (a linked pile not loaded: when its waiting
     * place has room), and it keeps what those take of the break's drops in {@link IntakePlan}'s order, returning the
     * rest. A stack counts into exactly one place: a pile's tally, the queue, or the returned list.
     */
    @Nonnull
    public DropReceivers.Receiver intakeReceiver() {
        return new DropReceivers.Receiver() {
            @Override
            public boolean wants(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> player,
                    @Nonnull String blockId, @Nonnull Vector3i pos) {
                return !intakePlan(store, player, blockId).isEmpty();
            }

            @Nonnull
            @Override
            public List<ItemStack> receive(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> player,
                    @Nonnull String blockId, @Nonnull Vector3i pos, @Nonnull List<ItemStack> drops) {
                return intakeReceive(store, player, blockId, drops);
            }
        };
    }

    /**
     * Where the worker's break of {@code blockId} would go ({@link IntakePlan}). Cost, cheapest question first: a
     * player with no link and no pile remembered ({@link StationIntakeMemo}) costs two component reads and one map read;
     * otherwise only the linked pile and the remembered piles of this world are read, each by its block key (never a
     * scan of the world's sections), each action's {@code Within}, {@code Link} and {@code Waits} read at most once per
     * {@link StationIntakeMemo#WITHIN_TTL_MS} for the worker. A remembered pile whose chunk is not loaded is kept, never
     * forgotten for that, and so is one a session works now (skipped this pass, as the linked pile is); one found
     * emptied, gone or another's is forgotten. The link itself ends only when its
     * station is found broken or no longer theirs ({@link LinkedPile#GONE}), never because the pile ran empty.
     */
    @Nonnull
    private IntakePlan intakePlan(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            @Nonnull String blockId) {
        try {
            PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
            if (playerRef == null) {
                return IntakePlan.NONE;
            }
            UUID playerUuid = playerRef.getUuid();
            StationLinkComponent link = linkOf(store, ref);
            boolean linked = link != null && link.isSet();
            List<String> remembered = intakeMemo.piles(playerUuid);
            if (!linked && remembered.isEmpty()) {
                return IntakePlan.NONE;
            }
            World world = store.getExternalData().getWorld();
            TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
            if (world == null || transform == null || !BlockStashes.isRegistered()) {
                return IntakePlan.NONE;
            }
            String worldUuid = String.valueOf(playerRef.getWorldUuid());
            String worldPrefix = StationAnchors.worldPrefix(worldUuid);
            Vector3d at = transform.getPosition();
            IntakeTarget linkedTarget = null;
            LinkWait waiting = null;
            String linkedKey = null;
            if (linked && worldUuid.equalsIgnoreCase(link.world())) {
                linkedKey = StationAnchors.blockKey(worldUuid, link.x(), link.y(), link.z());
                if (!sectionLoaded(world, link.x(), link.y(), link.z())) {
                    waiting = linkWaitOf(store, playerRef, playerUuid, link, blockId, linkedKey, false);
                } else if (!sessionWorkingAt(linkedKey)) {
                    // A pile someone works is read by its session alone (a cycle's inputs sit in its ledger, so the
                    // pile may read empty mid-cycle): it neither takes this break nor ends the link.
                    StationCustodyClaim claim = custodyClaimAt(world, link.x(), link.y(), link.z());
                    switch (linkedPileAt(world, claim, playerUuid, link.station(), link.action(),
                            link.x(), link.y(), link.z())) {
                        case GONE -> endLink(store, ref, playerRef, link);
                        // An emptied station stays linked: what it takes starts a new load in it, staged in the
                        // world's queue, whose delivery starts the load as a hand load does (deliverWaiting).
                        case EMPTIED -> waiting = linkWaitOf(store, playerRef, playerUuid, link, blockId, linkedKey,
                                true);
                        case LOADED -> {
                            if (linkReaches(store, playerRef, playerUuid, claim.stationId, claim.actionId)) {
                                linkedTarget = intakeTargetOf(store, playerRef, playerUuid, claim, blockId, at,
                                        link.x(), link.y(), link.z(), true);
                            }
                        }
                    }
                }
            }
            // The linked pile, when it takes this break first, is not offered again as a near one.
            String takenKey = linkedTarget != null ? linkedKey : null;
            List<IntakeTarget> near = new ArrayList<>(2);
            for (String key : remembered) {
                if (!key.startsWith(worldPrefix) || key.equals(takenKey)) {
                    continue; // a pile in another world is kept for when they are back there; the linked one is above
                }
                int[] c = StationAnchors.parseCoords(key);
                if (c == null) {
                    intakeMemo.forget(playerUuid, key);
                    continue;
                }
                if (!sectionLoaded(world, c[0], c[1], c[2])) {
                    continue; // its chunk is not loaded: kept, never forgotten for that
                }
                if (sessionWorkingAt(key)) {
                    continue; // worked now, read by its session alone (it may read empty mid-cycle): kept, skipped
                }
                StationCustodyClaim claim = custodyClaimAt(world, c[0], c[1], c[2]);
                if (claim == null || claim.totalQuantity() <= 0 || !claim.ownerId.equals(playerUuid)) {
                    intakeMemo.forget(playerUuid, key); // emptied, gone or not theirs
                    continue;
                }
                IntakeTarget target = intakeTargetOf(store, playerRef, playerUuid, claim, blockId, at,
                        c[0], c[1], c[2], false);
                if (target != null) {
                    near.add(target);
                }
            }
            near.sort(Comparator.comparingDouble(IntakeTarget::distanceSq));
            return linkedTarget == null && waiting == null && near.isEmpty() ? IntakePlan.NONE
                    : new IntakePlan(linkedTarget, waiting, near);
        } catch (Throwable t) {
            Log.fine("STATION intake read failed: " + t.getMessage());
            return IntakePlan.NONE;
        }
    }

    /** What a worker's pile at a station and action is, its chunk loaded ({@link #linkedPileAt}). */
    private enum LinkedPile {
        /** Their pile stands at that station and action, holding something. */
        LOADED,
        /**
         * The station stands, emptied, and is still theirs: no pile stands in it, or only an empty one of theirs at that
         * action. A link to it holds, and the next of what they break starts a new load in it.
         */
        EMPTIED,
        /** The station is broken or changed, or another's pile (or theirs at another action) stands in it. */
        GONE
    }

    /**
     * What the worker's pile at {@code stationId} and {@code actionId} is at the block, its chunk loaded, {@code claim}
     * being the block's claim: a link ends only on {@link LinkedPile#GONE} (the station broken, or no longer theirs),
     * never because the pile ran empty.
     */
    @Nonnull
    private LinkedPile linkedPileAt(@Nonnull World world, @Nullable StationCustodyClaim claim, @Nonnull UUID playerUuid,
            @Nullable String stationId, @Nullable String actionId, int x, int y, int z) {
        if (claim != null) {
            if (!claim.ownerId.equals(playerUuid) || !claim.stationId.equalsIgnoreCase(String.valueOf(stationId))
                    || !claim.actionId.equalsIgnoreCase(String.valueOf(actionId))) {
                return LinkedPile.GONE;
            }
            return claim.totalQuantity() > 0 ? LinkedPile.LOADED : LinkedPile.EMPTIED;
        }
        // No pile stands: the block itself says whether the station is still there.
        return stationId != null && stationId.equalsIgnoreCase(stationIdForBlockItem(blockItemIdAt(world, x, y, z)))
                ? LinkedPile.EMPTIED : LinkedPile.GONE;
    }

    /** Is the chunk section holding the block in memory (loaded), so its stash can be read? Never loads one. */
    private static boolean sectionLoaded(@Nonnull World world, int x, int y, int z) {
        try {
            return ChunkSections.at(world.getChunkStore(), x, y, z) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    /** The worker's saved link, or null when the component is not registered or not attached. */
    @Nullable
    private static StationLinkComponent linkOf(@Nonnull ComponentAccessor<EntityStore> store,
            @Nonnull Ref<EntityStore> ref) {
        ComponentType<EntityStore, StationLinkComponent> type = StationLinkComponent.getComponentType();
        return type == null || !ref.isValid() ? null : store.getComponent(ref, type);
    }

    /**
     * Does the worker's {@code Link} reach the station's action now (the action authors an intake {@code Link} that
     * reads 1 or more for them)? Read at most once per {@link StationIntakeMemo#WITHIN_TTL_MS}.
     */
    private boolean linkReaches(@Nonnull Store<EntityStore> store, @Nonnull PlayerRef playerRef,
            @Nonnull UUID playerUuid, @Nullable String stationId, @Nullable String actionId) {
        StationAsset asset = stationId == null ? null : StationCatalog.getInstance().getStation(stationId);
        if (asset == null || actionId == null) {
            return false;
        }
        ActionResolver.ResolvedAction action = ActionResolver.resolve(asset, actionId);
        StationAsset.Work work = action.getWork();
        StationAsset.Work.Intake intake = work != null ? work.getIntake() : null;
        return intake != null && intake.getLink() != null && intakeReading(playerUuid,
                "link|" + asset.getId() + "/" + action.getActionId(), intake.getLink(),
                () -> pressLookup(store, playerRef, asset, action, null)) > 0;
    }

    /**
     * The waiting place for the worker's linked pile whose chunk is not loaded, or null when nothing may wait for it
     * now: the link does not reach the action, the action's {@code Waits} reads 0, the pile would not take the block's
     * item even empty, or the worker's place in the queue is full. {@code staging}: the place for an emptied linked
     * station whose chunk is loaded ({@link LinkWait#staging}), bounded by the custody's {@code MaxQuantity} alone.
     */
    @Nullable
    private LinkWait linkWaitOf(@Nonnull Store<EntityStore> store, @Nonnull PlayerRef playerRef,
            @Nonnull UUID playerUuid, @Nonnull StationLinkComponent link, @Nonnull String blockId,
            @Nonnull String linkedKey, boolean staging) {
        ResourceType<EntityStore, StationIntakeQueue> queueType = StationIntakeQueue.getResourceType();
        String stationId = link.station();
        String actionId = link.action();
        StationAsset asset = stationId == null ? null : StationCatalog.getInstance().getStation(stationId);
        if (queueType == null || asset == null || actionId == null
                || !linkReaches(store, playerRef, playerUuid, stationId, actionId)) {
            return null;
        }
        ActionResolver.ResolvedAction action = ActionResolver.resolve(asset, actionId);
        StationAsset.Work.Intake intake = action.getWork() != null ? action.getWork().getIntake() : null;
        Custody custody = action.getCustody();
        if (intake == null || custody == null || (!staging && intake.getWaits() == null)) {
            return null;
        }
        int max = staging ? custody.effectiveMaxQuantity() : Math.min(custody.effectiveMaxQuantity(),
                intakeReading(playerUuid, "waits|" + asset.getId() + "/" + action.getActionId(), intake.getWaits(),
                        () -> pressLookup(store, playerRef, asset, action, null)));
        StationIntakeQueue queue = store.getResource(queueType);
        if (max <= 0 || queue == null) {
            return null;
        }
        ItemStack probe;
        try {
            probe = new ItemStack(blockId, 1);
        } catch (Throwable t) {
            return null; // a block with no item of its own drops nothing a pile could take
        }
        // Would the pile take the item at all? Read as an empty pile of theirs: its room and contents are read
        // again, live, when its chunk loads, and what it cannot take then comes back to them.
        StationCustody.PlacementRoute route = routeStack(custody.effectiveSockets(), null, playerUuid, custody, asset,
                action, probe, StationCustodyHeap.Allowance.NONE);
        if (!route.placed()) {
            return null;
        }
        String tellKey = playerUuid + "|" + linkedKey;
        if (queue.room(playerUuid, link.x(), link.y(), link.z(), asset.getId(), action.getActionId(), max) <= 0) {
            if (linkFullTold.add(tellKey)) {
                toast(playerRef, RpgMsg.tr("ui.station.intake.link_full"));
            }
            return null;
        }
        return new LinkWait(queue, link.x(), link.y(), link.z(), asset.getId(), action.getActionId(), max, tellKey,
                staging);
    }

    /** End the worker's link to a pile found gone, saved with them, and tell them once. */
    private void endLink(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef, @Nonnull StationLinkComponent link) {
        link.clear();
        PlayerRecords.changed(store, ref, StationLinkComponent.REGISTRY_ID);
        toast(playerRef, RpgMsg.tr("ui.station.intake.link_gone"));
    }

    /** One per-worker intake reading of an action, through the memo's cache (good for its TTL). */
    private int intakeReading(@Nonnull UUID playerUuid, @Nonnull String key, @Nonnull FactorFormula formula,
            @Nonnull Supplier<FactorLookup> lookup) {
        long now = System.currentTimeMillis();
        Integer cached = intakeMemo.cachedWithin(playerUuid, key, now);
        if (cached != null) {
            return cached;
        }
        int value = countOf(formula, lookup.get());
        intakeMemo.putWithin(playerUuid, key, value, now);
        return value;
    }

    /** Workers already told their linked pile's queue is full, by worker and pile, until it drains. */
    private final Set<String> linkFullTold = ConcurrentHashMap.newKeySet();

    /** Workers already told this login that their linked pile is not loaded and what it takes waits for it. */
    private final Set<String> linkWaitTold = ConcurrentHashMap.newKeySet();

    /** The per-player intake memo: loaded piles at intake actions and each action's cached {@code Within}. */
    private final StationIntakeMemo intakeMemo = new StationIntakeMemo();

    /**
     * Remember the pile at {@code blockKey} for {@code playerUuid} when {@code action} authors an intake, called when
     * they load it or press a pile of theirs (so a restart rebuilds the memo at the first press). Nothing otherwise.
     */
    private void intakeRemember(@Nonnull UUID playerUuid, @Nonnull String blockKey,
            @Nonnull ActionResolver.ResolvedAction action) {
        StationAsset.Work work = action.getWork();
        if (work != null && work.getIntake() != null) {
            intakeMemo.remember(playerUuid, blockKey);
        }
    }

    /** Drop everything the intake remembered of a player who left, and the lines told them this login. */
    public void intakeForget(@Nonnull UUID playerUuid) {
        intakeMemo.forgetPlayer(playerUuid);
        String prefix = playerUuid + "|";
        linkWaitTold.removeIf(key -> key.startsWith(prefix));
        linkFullTold.removeIf(key -> key.startsWith(prefix));
    }

    /**
     * One claim as an intake target for the worker's break of {@code blockId}, or null when it takes none. A pile
     * {@code Within} reaches ({@code anyDistance} false) must stand within the action's reading for them; the linked
     * pile ({@code anyDistance} true, its {@code Link} already read) may stand anywhere.
     */
    @Nullable
    private IntakeTarget intakeTargetOf(@Nonnull Store<EntityStore> store, @Nonnull PlayerRef playerRef,
            @Nonnull UUID playerUuid, @Nonnull StationCustodyClaim claim, @Nonnull String blockId,
            @Nonnull Vector3d at, int x, int y, int z, boolean anyDistance) {
        StationAsset asset = StationCatalog.getInstance().getStation(claim.stationId);
        if (asset == null) {
            return null;
        }
        ActionResolver.ResolvedAction action = ActionResolver.resolve(asset, claim.actionId);
        StationAsset.Work work = action.getWork();
        StationAsset.Work.Intake intake = work != null ? work.getIntake() : null;
        Custody custody = action.getCustody();
        if (intake == null || custody == null || (!anyDistance && intake.getWithin() == null)) {
            return null;
        }
        double dx = x + 0.5 - at.x;
        double dy = y + 0.5 - at.y;
        double dz = z + 0.5 - at.z;
        if (!anyDistance) {
            int within = Math.min(INTAKE_SCAN_MAX, intakeReading(playerUuid, claim.stationId + "/" + claim.actionId,
                    intake.getWithin(), () -> pressLookup(store, playerRef, asset, action, null)));
            if (within <= 0 || Math.abs(dx) > within || Math.abs(dy) > within || Math.abs(dz) > within) {
                return null;
            }
        }
        List<Custody.ResolvedSocket> sockets = custody.effectiveSockets();
        ItemStack probe;
        try {
            probe = new ItemStack(blockId, 1);
        } catch (Throwable t) {
            return null; // a block with no item of its own drops nothing a pile could take
        }
        StationCustody.PlacementRoute route = routeStack(sockets, claim, playerUuid, custody, asset, action, probe,
                StationCustodyHeap.Allowance.NONE);
        return route.placed() ? new IntakeTarget(claim, asset, action, custody, sockets, dx * dx + dy * dy + dz * dz)
                : null;
    }

    /**
     * Put what the worker's piles will take of {@code drops} into them in {@link IntakePlan}'s order (each stack through
     * the placement router's own acceptance, owner rule and room), keep what their linked pile not loaded may hold
     * waiting in the world's queue, and answer the rest. A stack counts into exactly one place: a pile's tally, the
     * queue, or the returned list.
     */
    @Nonnull
    private List<ItemStack> intakeReceive(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            @Nonnull String blockId, @Nonnull List<ItemStack> drops) {
        IntakePlan plan = intakePlan(store, ref, blockId);
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        if (plan.isEmpty() || playerRef == null) {
            return drops;
        }
        UUID playerUuid = playerRef.getUuid();
        List<ItemStack> left = drops;
        try {
            if (plan.linked() != null) {
                left = intoPile(plan.linked(), playerUuid, left);
            }
            if (plan.waiting() != null && !left.isEmpty()) {
                left = intoWaiting(plan.waiting(), playerUuid, playerRef, left);
            }
            for (IntakeTarget target : plan.near()) {
                if (left.isEmpty()) {
                    break;
                }
                left = intoPile(target, playerUuid, left);
            }
        } catch (Throwable t) {
            // Never let a throw reach the library: it would pass the offered drops on whole, counting again what a
            // pile or the queue already took. What stands in left is exactly what nothing took.
            Log.warn("STATION intake stopped: " + t.getMessage());
        }
        return left;
    }

    /**
     * Put what the pile takes of {@code stacks} into it for {@code playerUuid} (each stack through the placement
     * router's own acceptance, owner rule and room, the pile's own press size limiting each add) and answer the rest.
     * What was added stays added if a step throws, and only the rest is answered.
     */
    @Nonnull
    private static List<ItemStack> intoPile(@Nonnull IntakeTarget target, @Nonnull UUID playerUuid,
            @Nonnull List<ItemStack> stacks) {
        List<ItemStack> left = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            int remaining = stack.getQuantity();
            try {
                for (int n = 0; n < 256 && remaining > 0; n++) {
                    ItemStack offer = remaining == stack.getQuantity() ? stack : stack.withQuantity(remaining);
                    StationCustody.PlacementRoute route = routeStack(target.sockets(), target.claim(), playerUuid,
                            target.custody(), target.asset(), target.action(), offer,
                            StationCustodyHeap.Allowance.NONE);
                    if (!route.placed()) {
                        break;
                    }
                    int moved = Math.min(route.quantity(), remaining);
                    target.claim().addTo(route.socket().id(), playerUuid, stack.getItemId(), moved);
                    remaining -= moved; // counted out the moment it is in the pile, before anything else can throw
                    target.claim().markDirty();
                }
            } catch (Throwable t) {
                Log.warn("STATION intake stopped mid-stack: " + t.getMessage());
            }
            if (remaining > 0) {
                left.add(remaining == stack.getQuantity() ? stack : stack.withQuantity(remaining));
            }
        }
        return left;
    }

    /**
     * Keep what may wait of {@code stacks} for the worker's linked pile not loaded, or staged for a new load in their
     * emptied linked station (plain stacks only, up to its waiting room), and answer the rest. Tells them once a login
     * that their pile is not loaded and the items wait (never for a staged wait), and once (until the queue drains)
     * when it is full.
     */
    @Nonnull
    private List<ItemStack> intoWaiting(@Nonnull LinkWait wait, @Nonnull UUID playerUuid,
            @Nonnull PlayerRef playerRef, @Nonnull List<ItemStack> stacks) {
        List<ItemStack> left = new ArrayList<>(stacks.size());
        boolean kept = false;
        for (ItemStack stack : stacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            int keep = 0;
            ItemStack rest = stack;
            try {
                if (isPlainStack(stack)) {
                    keep = Math.min(stack.getQuantity(), wait.queue().room(playerUuid, wait.x(), wait.y(), wait.z(),
                            wait.stationId(), wait.actionId(), wait.max()));
                    // The rest is made before anything is kept, so a throw keeps nothing and the stack passes on whole.
                    rest = keep <= 0 ? stack : keep < stack.getQuantity() ? stack.withQuantity(stack.getQuantity() - keep)
                            : null;
                    if (keep > 0) {
                        wait.queue().add(playerUuid, wait.x(), wait.y(), wait.z(), wait.stationId(), wait.actionId(),
                                stack.getItemId(), keep, wait.max());
                    }
                }
            } catch (Throwable t) {
                Log.warn("STATION intake could not keep a stack waiting: " + t.getMessage());
                keep = 0;
                rest = stack;
            }
            kept |= keep > 0;
            if (rest != null) {
                left.add(rest);
            }
        }
        try {
            if (kept && !wait.staging() && linkWaitTold.add(wait.tellKey())) {
                toast(playerRef, RpgMsg.tr("ui.station.intake.link_waiting"));
            }
            if (!left.isEmpty() && wait.queue().room(playerUuid, wait.x(), wait.y(), wait.z(), wait.stationId(),
                    wait.actionId(), wait.max()) <= 0 && linkFullTold.add(wait.tellKey())) {
                toast(playerRef, RpgMsg.tr("ui.station.intake.link_full"));
            }
        } catch (Throwable t) {
            Log.fine("STATION intake line failed: " + t.getMessage());
        }
        return left;
    }

    /**
     * A stack the queue can keep as an item id and a count alone: no metadata and its durability whole, so the one
     * made again from those when it leaves the queue is the very same stack.
     */
    private static boolean isPlainStack(@Nonnull ItemStack stack) {
        Set<String> metadata = ItemReadings.metadataKeys(stack); // null: cannot tell, so not plain
        return metadata != null && metadata.isEmpty() && stack.getDurability() == stack.getMaxDurability();
    }

    /**
     * {@code Work.Intake.Link} at a hand load: when the action authors a {@code Link} that reads 1 or more for the
     * loader, the pile they just loaded becomes their linked pile (saved with them), and a link that moved is told at
     * the pile, with how to move or end it. Never throws.
     */
    private void intakeLinkOnLoad(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef, @Nonnull StationAsset asset, @Nonnull ActionResolver.ResolvedAction action,
            int blockX, int blockY, int blockZ) {
        try {
            StationAsset.Work work = action.getWork();
            StationAsset.Work.Intake intake = work != null ? work.getIntake() : null;
            if (intake == null || intake.getLink() == null || playerRef.getWorldUuid() == null
                    || countOf(intake.getLink(), pressLookup(store, playerRef, asset, action, null)) <= 0) {
                return;
            }
            StationLinkComponent link = linkOf(store, ref);
            if (link == null) {
                return;
            }
            if (link.linkTo(String.valueOf(playerRef.getWorldUuid()), blockX, blockY, blockZ, asset.getId(),
                    action.getActionId())) {
                PlayerRecords.changed(store, ref, StationLinkComponent.REGISTRY_ID);
                toast(playerRef, RpgMsg.tr("ui.station.intake.linked"));
            }
        } catch (Throwable t) {
            Log.fine("STATION intake link failed: " + t.getMessage());
        }
    }

    // ==================== the intake queue: what waits for a linked pile, delivered when its chunk loads ==========

    /** When each world's queue pass may next run (wall-clock ms), on the unattended pass's interval; evicted with the world. */
    private final ConcurrentHashMap<World, Long> intakeQueueNextRunAtMs = new ConcurrentHashMap<>();

    /**
     * The per-world queue pass, riding the frame drain beside the unattended pass and on its interval: every entry of
     * this world's saved {@link StationIntakeQueue} whose pile's chunk is loaded is delivered. What its pile takes goes
     * into it for its worker (a pile that stands as theirs at the station and action it was sent to, through the
     * placement router, as a break's drops would), or into a new load in the worker's emptied linked station once they
     * are in this world; what it cannot take, or all of it when the pile is gone, comes back to the worker, into their
     * bag and at their feet past that, once they are in this world, told once; until then it keeps waiting, saved.
     * Never throws into the drain.
     */
    private void tickIntakeQueue(@Nonnull World world, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        try {
            ResourceType<EntityStore, StationIntakeQueue> type = StationIntakeQueue.getResourceType();
            if (type == null || !BlockStashes.isRegistered()) {
                return;
            }
            long now = System.currentTimeMillis();
            Long next = intakeQueueNextRunAtMs.get(world);
            if (next != null && now < next) {
                return;
            }
            RpgStationsSettingsAsset.Limits l = limits();
            intakeQueueNextRunAtMs.put(world, now + (l != null ? l.effectiveUnattendedIntervalMs()
                    : RpgStationsSettingsAsset.Limits.DEFAULT_UNATTENDED_INTERVAL_MS));
            StationIntakeQueue queue = store.getResource(type);
            if (queue == null || queue.isEmpty()) {
                return;
            }
            for (StationIntakeQueue.Waiting waiting : queue.entries()) {
                if (sectionLoaded(world, waiting.x, waiting.y, waiting.z)) {
                    deliverWaiting(world, store, commandBuffer, waiting);
                }
            }
            queue.removeEmpty();
        } catch (Throwable t) {
            Log.warn("STATION intake queue pass failed: " + t.getMessage());
        }
    }

    /**
     * One entry whose pile's chunk is loaded: into the pile what it takes, back to the worker what it does not once
     * they are in this world. A station that stands emptied and is still the worker's linked one takes it as a new
     * load once they are in this world, started as a hand load starts one ({@link #settleIntakeLoad}); until then it
     * keeps waiting. Each item leaves the entry only for the place it lands, so nothing is counted twice and nothing is
     * lost if a step throws.
     */
    private void deliverWaiting(@Nonnull World world, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull StationIntakeQueue.Waiting waiting) {
        UUID owner = waiting.ownerId();
        if (owner == null) {
            return;
        }
        String worldUuid = String.valueOf(worldUuidOf(world));
        String blockKey = StationAnchors.blockKey(worldUuid, waiting.x, waiting.y, waiting.z);
        if (sessionWorkingAt(blockKey)) {
            return; // a pile someone works is its session's (it may read empty mid-cycle): it keeps waiting
        }
        StationCustodyClaim claim = custodyClaimAt(world, waiting.x, waiting.y, waiting.z);
        Ref<EntityStore> ownerRef = playerRefIn(store, owner);
        LinkedPile pile = linkedPileAt(world, claim, owner, waiting.station, waiting.action,
                waiting.x, waiting.y, waiting.z);
        StationLinkComponent link = ownerRef == null ? null : linkOf(store, ownerRef);
        boolean linkedHere = link != null && link.isSet() && link.isAt(worldUuid, waiting.x, waiting.y, waiting.z)
                && String.valueOf(link.station()).equalsIgnoreCase(String.valueOf(waiting.station))
                && String.valueOf(link.action()).equalsIgnoreCase(String.valueOf(waiting.action));
        IntakeTarget target = null;
        boolean created = false;
        if (pile == LinkedPile.LOADED) {
            target = pileTargetOf(claim);
        } else if (pile == LinkedPile.EMPTIED) {
            if (ownerRef == null) {
                return; // a new load is the worker's own, read of them as a hand load is: it keeps waiting, saved
            }
            if (linkedHere) {
                if (claim == null && !atStashCap(world, waiting.x, waiting.y, waiting.z)) {
                    claim = ensureClaimAt(world, owner, String.valueOf(waiting.station), String.valueOf(waiting.action),
                            waiting.x, waiting.y, waiting.z);
                    created = claim != null;
                }
                target = claim != null ? pileTargetOf(claim) : null;
            }
        } else if (linkedHere) {
            // The station is broken or no longer theirs: the link ends, and what waited comes back to them below.
            PlayerRef linkerRef = store.getComponent(ownerRef, PlayerRef.getComponentType());
            if (linkerRef != null) {
                endLink(store, ownerRef, linkerRef, link);
            }
        }
        if (target != null) {
            int before = target.claim().totalQuantity();
            for (Map.Entry<String, Integer> item : new ArrayList<>(waiting.items().entrySet())) {
                List<ItemStack> offered = stacksOf(item.getKey(), item.getValue());
                if (offered.isEmpty()) {
                    continue; // an item no pack loads now: it keeps waiting
                }
                int left = quantityOf(intoPile(target, owner, offered));
                waiting.take(item.getKey(), item.getValue() - left);
            }
            if (pile == LinkedPile.EMPTIED) {
                if (target.claim().totalQuantity() > before) {
                    settleIntakeLoad(world, store, ownerRef, target, blockKey, commandBuffer);
                } else if (created) {
                    removeStashAt(world, waiting.x, waiting.y, waiting.z); // nothing went in: no pile was started
                }
            }
        } else if (created) {
            removeStashAt(world, waiting.x, waiting.y, waiting.z);
        }
        String tellKey = owner + "|" + blockKey;
        if (waiting.isEmpty()) {
            linkFullTold.remove(tellKey);
            return;
        }
        TransformComponent transform = ownerRef == null ? null
                : store.getComponent(ownerRef, TransformComponent.getComponentType());
        if (transform == null) {
            return; // they are not in this world: it keeps waiting, saved, for when they are
        }
        Vector3d feet = transform.getPosition();
        int bx = (int) Math.floor(feet.x);
        int by = (int) Math.floor(feet.y) - 1;
        int bz = (int) Math.floor(feet.z);
        int back = 0;
        for (Map.Entry<String, Integer> item : new ArrayList<>(waiting.items().entrySet())) {
            List<ItemStack> stacks = stacksOf(item.getKey(), item.getValue());
            if (stacks.isEmpty()) {
                continue;
            }
            waiting.take(item.getKey(), item.getValue());
            handBackToOwner(commandBuffer, store, ownerRef, stacks, bx, by, bz);
            back += quantityOf(stacks);
        }
        linkFullTold.remove(tellKey);
        PlayerRef playerRef = store.getComponent(ownerRef, PlayerRef.getComponentType());
        if (back > 0 && playerRef != null) {
            toast(playerRef, RpgMsg.tr("ui.station.intake.link_back", back));
        }
    }

    /** The pile as an intake target with no distance (its station, action and custody read from the claim), or null. */
    @Nullable
    private static IntakeTarget pileTargetOf(@Nonnull StationCustodyClaim claim) {
        StationAsset asset = StationCatalog.getInstance().getStation(claim.stationId);
        if (asset == null) {
            return null;
        }
        ActionResolver.ResolvedAction action = ActionResolver.resolve(asset, claim.actionId);
        Custody custody = action.getCustody();
        return custody == null ? null
                : new IntakeTarget(claim, asset, action, custody, custody.effectiveSockets(), 0.0);
    }

    /**
     * A load the queue started in the worker's emptied linked station, settled as a hand load settles one at the press:
     * the pile remembered for the intake, the block flipped to its Loaded look, the load stamped for unattended work
     * read of the worker ({@link #stampUnattendedLoad}), the block indexed for the unattended pass and its display prop
     * spawned. Says nothing (the worker is away from the pile). Never throws.
     */
    private void settleIntakeLoad(@Nonnull World world, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ownerRef, @Nonnull IntakeTarget target, @Nonnull String blockKey,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        try {
            StationCustodyClaim claim = target.claim();
            intakeRemember(claim.ownerId, blockKey, target.action());
            flipCustodyState(world, claim.blockX, claim.blockY, claim.blockZ, target.custody(), true);
            PlayerRef playerRef = store.getComponent(ownerRef, PlayerRef.getComponentType());
            if (playerRef != null) {
                stampUnattendedLoad(world, claim.blockX, claim.blockY, claim.blockZ, store, playerRef, target.asset(),
                        target.action(), null);
            }
            registerUnattendedIfEnabled(blockKey, target.action());
            respawnDisplayIfMissing(claim, blockKey, commandBuffer);
        } catch (Throwable t) {
            Log.fine("STATION intake load settle failed at " + blockKey + ": " + t.getMessage());
        }
    }

    /** The worker's entity in this world's store, or null when they are offline, elsewhere or between worlds. */
    @Nullable
    private static Ref<EntityStore> playerRefIn(@Nonnull Store<EntityStore> store, @Nonnull UUID player) {
        try {
            PlayerRef playerRef = Universe.get().getPlayer(player);
            Ref<EntityStore> ref = playerRef == null ? null : playerRef.getReference();
            return ref != null && ref.isValid() && ref.getStore() == store ? ref : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * {@code count} of {@code itemId} as plain stacks of at most the item's own stack size; empty when no pack loads
     * the item now (it then keeps waiting rather than being lost).
     */
    @Nonnull
    private static List<ItemStack> stacksOf(@Nonnull String itemId, int count) {
        List<ItemStack> out = new ArrayList<>();
        try {
            Item item = Item.getAssetMap().getAsset(itemId);
            if (item == null || count <= 0) {
                return out;
            }
            int size = Math.max(1, item.getMaxStack());
            for (int left = count; left > 0; left -= size) {
                out.add(new ItemStack(itemId, Math.min(size, left)));
            }
        } catch (Throwable t) {
            Log.fine("STATION intake queue could not make '" + itemId + "': " + t.getMessage());
            out.clear();
        }
        return out;
    }

    private static int quantityOf(@Nonnull List<ItemStack> stacks) {
        int n = 0;
        for (ItemStack stack : stacks) {
            n += stack == null ? 0 : stack.getQuantity();
        }
        return n;
    }

    /**
     * What this presser may heap at this action ({@code Work.Heap}): the most pieces a single-item socket holds and the
     * highest quality a further piece may carry, both read of the presser here. {@link StationCustodyHeap.Allowance#NONE}
     * when the action authors no heap or the presser's maximum reads 1 or less.
     */
    @Nonnull
    private static StationCustodyHeap.Allowance heapAllowanceOf(@Nonnull Store<EntityStore> store,
            @Nonnull PlayerRef playerRef, @Nonnull StationAsset asset, @Nonnull ActionResolver.ResolvedAction action) {
        StationAsset.Work work = action.getWork();
        StationAsset.Work.Heap heap = work != null ? work.getHeap() : null;
        if (heap == null || heap.getMax() == null) {
            return StationCustodyHeap.Allowance.NONE;
        }
        FactorLookup lookup = pressLookup(store, playerRef, asset, action, null);
        int max = countOf(heap.getMax(), lookup);
        if (max <= 1) {
            return StationCustodyHeap.Allowance.NONE;
        }
        Double qualityMax = heap.getQualityMax() != null ? (double) countOf(heap.getQualityMax(), lookup) : null;
        return new StationCustodyHeap.Allowance(max, qualityMax);
    }

    /** The most further pieces one load-all press places (an anti-runaway ceiling, not a balance knob). */
    private static final int LOAD_ALL_MAX_PIECES = 64;

    /**
     * {@code Work.LoadAll}, after a crouched press placed a piece: go on placing the presser's next accepted piece from
     * their bag, one {@link #placeIntoCustody} each (the same press size, room and owner rules, the same removal
     * transaction, the same metadata-keeping stash for a single-item socket), while the custody has room and a piece
     * at or under the presser's {@code QualityMax} is left. Returns how many more it placed.
     *
     * <p><b>Where each piece goes.</b> Out of its bag slot and into a socket's pile in one call, the removal's own
     * transaction moving exactly the quantity placed, so no piece is in both; a piece with no room left stays in the
     * bag; nothing is placed but through the same route a plain press takes, on the world thread inside the one press,
     * so no logout, unload or other player's press lands between pieces.
     */
    private int loadAll(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull World world, @Nonnull String blockKey,
            @Nonnull UUID playerUuid, @Nonnull PlayerRef playerRef, @Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, @Nonnull Custody custody,
            @Nonnull List<Custody.ResolvedSocket> sockets, int blockX, int blockY, int blockZ) {
        StationAsset.Work work = action.getWork();
        StationAsset.Work.LoadAll loadAll = work != null ? work.getLoadAll() : null;
        if (loadAll == null || loadAll.getQualityMax() == null) {
            return 0;
        }
        int qualityMax = countOf(loadAll.getQualityMax(), pressLookup(store, playerRef, asset, action, null));
        if (qualityMax <= 0) {
            return 0;
        }
        Predicate<ItemStack> withinQuality = stack -> {
            Double quality = ItemReadings.quality(stack);
            return quality != null && quality <= qualityMax;
        };
        StationCustodyHeap.Allowance heapAllowance = heapAllowanceOf(store, playerRef, asset, action);
        int placed = 0;
        for (int n = 0; n < LOAD_ALL_MAX_PIECES; n++) {
            StationCustodyClaim claim = custodyClaimAt(world, blockX, blockY, blockZ);
            if (claim != null && claim.totalQuantity() >= custody.effectiveMaxQuantity() && !heapAllowance.heaps()) {
                break;
            }
            InventoryMatch found = findFirstCustodyMatchInInventory(store, ref, custody, sockets, asset, action,
                    (short) -1, claim, playerUuid, heapAllowance, withinQuality);
            if (found == null) {
                break;
            }
            int moved = placeIntoCustody(store, ref, commandBuffer, world, blockKey, playerUuid, asset.getId(),
                    action.getActionId(), found.container(), found.slot(), found.stack(), custody, found.socket(),
                    heapAllowance, blockX, blockY, blockZ);
            if (moved <= 0) {
                break;
            }
            placed++;
        }
        return placed;
    }

    /** As the plain scan, taking only stacks {@code also} accepts as well (a load-all press's quality ceiling). */
    @Nullable
    private static InventoryMatch findFirstCustodyMatchInInventory(@Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull Custody custody,
            @Nonnull List<Custody.ResolvedSocket> sockets, @Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, short skipSlot,
            @Nullable StationCustodyClaim claim, @Nonnull UUID playerUuid,
            @Nonnull StationCustodyHeap.Allowance heap, @Nonnull Predicate<ItemStack> also) {
        try {
            CombinedItemContainer combined =
                    InventoryComponent.getCombined(store, ref, InventoryComponent.HOTBAR_STORAGE_BACKPACK);
            short capacity = combined.getCapacity();
            for (short slot = 0; slot < capacity; slot++) {
                if (slot == skipSlot) {
                    continue;
                }
                ItemStack stack = combined.getItemStack(slot);
                if (ItemStack.isEmpty(stack) || !also.test(stack)) {
                    continue;
                }
                StationCustody.PlacementRoute route =
                        routeStack(sockets, claim, playerUuid, custody, asset, action, stack, heap);
                if (route.placed()) {
                    return new InventoryMatch(combined, slot, stack, route.socket());
                }
            }
        } catch (Throwable t) {
            Log.warn("STATION custody inventory-fallback scan failed: " + t.getMessage());
        }
        return null;
    }

    /**
     * Moves the routed quantity of {@code matchedStack}'s source slot into {@code socket}'s pile
     * of the block's claim (minting its chunk-persisted stash, owned by {@code playerUuid}, on
     * first placement), removing exactly that amount from {@code sourceContainer}'s
     * {@code sourceSlot}. The quantity is {@link StationCustody#placeableQuantity(int, int, int,
     * int, int, Integer)}'s smallest-of: the socket's press size ({@code PlacePerPress}, absent =
     * the whole held stack), the held count, the socket's remaining room (its min-of-caps
     * capacity) and the block's remaining room (the custody-level cap over ALL piles). Returns
     * the amount actually moved (0 = nothing eligible / no room / the stash could not be minted /
     * the slot removal failed). Ends with ONE {@code markDirty}, so the tally (and any unique
     * stack) is flagged for the chunk save the moment it lands.
     *
     * <p><b>Metadata-preserving single-item placement</b>: when the socket's effective capacity
     * is 1 (the anvil's Enhance action - one specific weapon, not a fungible resource pile), the
     * REAL removed {@link ItemStack} (durability/prior-enhancement metadata intact, via the
     * removal transaction's {@code getOutput()}) is stashed on that socket's pile
     * ({@link StationCustodyClaim#setUniqueStack(String, ItemStack)}) alongside the count
     * bookkeeping every pile keeps - {@code toItemStacks} then returns THAT stack on hand-back
     * instead of synthesizing a bare fresh one, the Stamp step reads/mutates it directly, and it
     * persists with the stash through the engine's own item codec. The bulk fungible-resource
     * case (the sawmill's logs, any capacity above 1) is unaffected - only the count map matters
     * there.
     *
     * <p><b>Display spawn</b>: {@link #spawnDisplayIfAbsent} - the placed-as-entity visual plus
     * its volatile handle, spawned only when the SOCKET carries a {@code Display} group and no
     * live prop stands for that socket yet (true on first placement, a no-op guard on every
     * top-up). A failed spawn never blocks the placement, which already succeeded.
     *
     * <p>Takes an explicit {@code sourceContainer}/{@code sourceSlot}/{@code matchedStack} so
     * BOTH the held-item placement AND the {@link #findFirstCustodyMatchInInventory} fallback go
     * through the IDENTICAL press + top-up + cap math, metadata-preserving single-item
     * path, and display-spawn logic - one engine, two candidate sources. {@code commandBuffer}
     * (never {@code store}) feeds the display spawn: {@code store.addEntity} throws
     * {@code IllegalStateException} when called from an interaction handler (this call site runs
     * inside {@code toggle()}, itself inside the store's processing lock).
     */
    private int placeIntoCustody(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull World world, @Nonnull String blockKey,
            @Nonnull UUID playerUuid, @Nonnull String stationId, @Nonnull String actionId,
            @Nonnull ItemContainer sourceContainer, short sourceSlot, @Nonnull ItemStack matchedStack,
            @Nonnull Custody custody, @Nonnull Custody.ResolvedSocket socket,
            @Nonnull StationCustodyHeap.Allowance heap, int blockX, int blockY, int blockZ) {
        String itemId = matchedStack.getItemId();
        if (itemId == null || itemId.isBlank()) {
            return 0;
        }
        StationCustodyClaim claim = custodyClaimAt(world, blockX, blockY, blockZ);
        int pileTotal = claim != null ? claim.totalQuantity(socket.id()) : 0;
        int blockTotal = claim != null ? claim.totalQuantity() : 0;
        int moveCount = StationCustody.placeableQuantity(pileTotal, blockTotal, matchedStack.getQuantity(),
                socket.maxQuantity(), custody.effectiveMaxQuantity(), socket.placePerPress());
        // A heap (Work.Heap): the socket is full of its first piece, but a placer who may heap adds a further piece
        // of the very same item beside it, one piece a press, taking no block room.
        boolean heapPiece = false;
        if (moveCount <= 0 && claim != null && StationCustody.heapPieceFits(heap, claim, socket,
                claim.items(socket.id()), pileTotal, itemId, ItemReadings.quality(matchedStack))) {
            moveCount = 1;
            heapPiece = true;
        }
        if (moveCount <= 0) {
            return 0;
        }
        // The stash is minted BEFORE anything leaves the inventory, so a section that cannot hold
        // one (unloaded, unregistered store, another consumer's stash) denies with the player's
        // items untouched; a mint whose removal then fails is taken back out again below.
        boolean created = false;
        if (claim == null) {
            claim = ensureClaimAt(world, playerUuid, stationId, actionId, blockX, blockY, blockZ);
            if (claim == null) {
                return 0;
            }
            created = true;
        }
        ItemStack movedStack;
        try {
            var transaction = sourceContainer.removeItemStackFromSlot(sourceSlot, moveCount);
            movedStack = transaction != null ? transaction.getOutput() : null;
        } catch (Throwable t) {
            Log.warn("STATION custody placement removal failed: " + t.getMessage());
            if (created) {
                removeStashAt(world, blockX, blockY, blockZ);
            }
            return 0;
        }
        claim.addTo(socket.id(), playerUuid, itemId, moveCount);
        if (heapPiece) {
            if (movedStack != null) {
                claim.addHeapStack(socket.id(), movedStack);
            }
        } else if (socket.maxQuantity() == 1 && movedStack != null) {
            claim.setUniqueStack(socket.id(), movedStack);
        }
        claim.markDirty();
        spawnDisplayIfAbsent(blockKey, socket.id(), socket.display(), claim, itemId, commandBuffer,
                blockX, blockY, blockZ);
        return moveCount;
    }

    /**
     * The primary block's custody hand-back, from {@link #stop} on every reason whose player is
     * still present ({@link #custodyReturnsAtStop}): hands back the piles OWNED BY this session's
     * player - to the owner hotbar-first then backpack storage (via {@link ItemGrantUtil}), else
     * dropped at the block once - and removes each handed-back pile. A pile belonging to someone
     * ELSE (a shared station another player contributed to) stays standing in the world stash,
     * its display prop untouched; the stash itself is removed only once its last pile is gone,
     * and the block flips back to its Empty custody state only once nothing is left in it. A
     * session whose world can no longer be resolved leaves everything standing instead - the
     * stash is chunk-persisted, so nothing is lost by leaving it.
     *
     * <p>{@code s.ref.getStore()} (not the {@code store} parameter {@link #stop} may have been
     * handed as {@code null}) is the store source for the give-back - a valid ref always knows its
     * own owning store. {@code commandBuffer} (nullable, forwarded from {@link #stop}) is what the
     * display despawn uses; a {@code null} commandBuffer (the damage/death hooks' degenerate
     * cases) leaves the display entity behind, and it is {@code NonSerialized} so it cannot
     * survive a restart regardless.
     */
    private void returnCustody(@Nonnull StationSession s, @Nullable Custody custody,
            @Nullable CommandBuffer<EntityStore> commandBuffer) {
        if (s.blockKey == null) {
            return;
        }
        World world = sessionWorld(s);
        if (world == null) {
            // No world to read the chunk through: the placed input stays in the world stash,
            // collected at the block on the next interaction.
            return;
        }
        StationCustodyClaim claim = custodyClaimAt(world, s.blockX, s.blockY, s.blockZ);
        if (claim == null) {
            return;
        }
        // The D38 window case rides inside pilesToHandBack: a pile under an OPEN ready window
        // belongs to the WORLD now - the produced batch stays in it and the window keeps running,
        // so a stop neither refunds the already-produced output nor duplicates it. The batch is
        // gathered later (press-F on its display), or expires into its Overdone items where it
        // stands.
        List<String> ownedPiles = pilesToHandBack(claim, s.playerUuid);
        String windowedSocket = claim.donenessWindowStart() != null ? claim.donenessWindowSocketId() : null;
        if (ownedPiles.isEmpty()) {
            // Nothing of this session's player to touch (a windowed pile stays standing) - never
            // silently swallow another player's placed items.
            if (windowedSocket != null && custody != null) {
                setBlockState(world, s.blockX, s.blockY, s.blockZ,
                        StationDoneness.restingStateName(custody.getStates(), claim.totalQuantity() > 0,
                                true, claim.anyDonenessOverdoneMarked()));
            }
            return;
        }
        Store<EntityStore> ownerStore = null;
        if (s.ref != null && s.ref.isValid()) {
            try {
                ownerStore = s.ref.getStore();
            } catch (Throwable ignored) {
                ownerStore = null;
            }
        }
        // A hand-back is a gather too: any unattended accrual on the piles this player is taking
        // pays out to them here (decision 90), before the piles leave the stash.
        grantAccruedAtGather(world, claim, ownedPiles, ownerStore, s.ref, s.playerRef, commandBuffer);
        List<ItemStack> stacks = new ArrayList<>();
        for (String socketId : ownedPiles) {
            stacks.addAll(claim.toItemStacks(socketId));
            claim.removePile(socketId);
            despawnDisplay(s.blockKey, socketId, commandBuffer);
        }
        boolean stashGone = !claim.hasAnyPile();
        if (stashGone) {
            removeOrDemoteStashAt(world, s.blockX, s.blockY, s.blockZ);
            despawnDisplay(s.blockKey, commandBuffer);
        } else {
            claim.markDirty();
        }
        handBackToOwner(commandBuffer, ownerStore, s.ref, stacks, s.blockX, s.blockY, s.blockZ);
        if (custody != null && (claim.isEmpty() || windowedSocket != null)) {
            // Resting-state reset: Empty when nothing is left; a standing windowed pile keeps its
            // Ready look (or Loaded where none is authored).
            setBlockState(world, s.blockX, s.blockY, s.blockZ,
                    StationDoneness.restingStateName(custody.getStates(), claim.totalQuantity() > 0,
                            windowedSocket != null, claim.anyDonenessOverdoneMarked()));
        }
    }

    /**
     * Hands the WHOLE claim's contents (every pile) to {@code ownerRef}'s owner - PER STACK,
     * hotbar-first, then backpack storage, then dropped at the block (round-5 refinement 1, via
     * {@link ItemGrantUtil} - supersedes this method's old ALL-OR-NOTHING
     * batch-against-storage-only check: a claim holding several distinct item ids can land some
     * in the hotbar, some in the backpack, and only the genuine overflow on the ground). The
     * remote-anchor sweep's ({@link #releaseAnchorClaims}) whole-claim form; the primary-block
     * stop ({@link #returnCustody}) and press-F retrieval ({@link #retrieveCustody}) hand back
     * PER PILE through {@link #handBackToOwner} directly, since a shared station's foreign piles
     * must stay standing. Returns the stacks that actually landed IN INVENTORY (hotbar or
     * backpack, excluding anything dropped). No-op (empty result) when {@code claim} is empty.
     * Never throws.
     *
     * <p>{@code commandBuffer} is the tick-safe entity accessor the ground-drop fallback needs -
     * see {@link #handBackToOwner}, which is where the whole hand-back actually happens.
     */
    @Nonnull
    private static List<ItemStack> giveClaimToOwner(@Nullable CommandBuffer<EntityStore> commandBuffer,
            @Nullable Store<EntityStore> ownerStore,
            @Nullable Ref<EntityStore> ownerRef, @Nonnull StationCustodyClaim claim,
            int blockX, int blockY, int blockZ) {
        if (claim.isEmpty()) {
            return List.of();
        }
        return handBackToOwner(commandBuffer, ownerStore, ownerRef, claim.toItemStacks(),
                blockX, blockY, blockZ);
    }

    /**
     * THE ONE hand-back engine every "give these stacks back to the station's owner" path in this
     * class routes through - the custody hand-back ({@link #returnCustody}), the remote-anchor
     * sweep ({@link #releaseAnchorClaims}), the press-F retrieval ({@link #retrieveCustody}) and
     * the in-flight iteration refund ({@link #refundIterationLedger}) alike. Per stack: hotbar
     * first, then backpack storage, then dropped at the block; an unreachable owner sends every
     * stack straight to the ground. Returns the stacks that actually landed IN INVENTORY
     * (excluding anything dropped), so a caller can notify for exactly what the player received.
     * Never throws.
     *
     * <p><b>Pass the live {@code commandBuffer} whenever the caller holds one.</b> The ground-drop
     * fallback SPAWNS an entity, and {@code Store#addEntity} asserts (throwing {@code
     * IllegalStateException("Store is currently processing!")}) when called from inside a
     * system/interaction tick - the same processing-lock hazard the custody display spawn/despawn
     * already routes around. A {@code null} buffer on an in-tick path once lost the overflow (an
     * inventory-full session stop handed the player nothing and dropped nothing); the library's
     * one-accessor spawn now re-queues such a drop onto the world thread, so it lands a tick late,
     * but the buffer still lands it in the same tick.
     */
    @Nonnull
    private static List<ItemStack> handBackToOwner(@Nullable CommandBuffer<EntityStore> commandBuffer,
            @Nullable Store<EntityStore> ownerStore, @Nullable Ref<EntityStore> ownerRef,
            @Nonnull List<ItemStack> stacks, int blockX, int blockY, int blockZ) {
        if (stacks.isEmpty()) {
            return List.of();
        }
        // Try-guarded: the caller has already removed the block's stash by this point - an
        // unguarded throw here would escape entirely (never reaching the drop-at-block fallback
        // below), silently losing the items. Degrading to "no player found" routes every stack
        // through the SAME drop-at-block fallback every other unreachable-owner case already uses.
        Player player;
        try {
            player = ownerStore != null && ownerRef != null && ownerRef.isValid()
                    ? ownerStore.getComponent(ownerRef, Player.getComponentType()) : null;
        } catch (Throwable t) {
            Log.warn("STATION custody give player lookup failed: " + t.getMessage());
            player = null;
        }
        if (player == null) {
            dropCustodyAtBlock(commandBuffer, ownerStore, blockX, blockY, blockZ, stacks);
            return List.of();
        }
        List<ItemStack> landedInInventory = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            try {
                if (ItemGrantUtil.grant(player, stack, commandBuffer, ownerStore, blockX, blockY, blockZ)
                        != InventoryGrant.Landed.FALLBACK) {
                    landedInInventory.add(stack);
                }
            } catch (Throwable t) {
                Log.warn("STATION custody give failed for '" + stack.getItemId() + "': " + t.getMessage());
                dropCustodyAtBlock(commandBuffer, ownerStore, blockX, blockY, blockZ, List.of(stack));
            }
        }
        return landedInInventory;
    }

    // ==================== Press-F custody retrieval (new feature) ====================

    /**
     * Press-F custody retrieval: the target is the PLACED-AS-ENTITY display entity itself (design
     * section 9's visual, phase 2 leg G), pressed via its own registered {@code Interactions}
     * entry ({@code interaction.StationRetrieveInteraction}, set at spawn by {@link
     * StationCustodyDisplay}). Resolves the clicked entity back to its owning (blockKey, SOCKET)
     * pair by NETWORK ID over the composite display-key side map (comparing {@code NetworkId}
     * values rather than {@code Ref} identity keeps the matching decision core engine-free and
     * unit-testable - see {@link StationCustodyRetrieval}), scoped to the PRESSER'S OWN WORLD
     * because a network id is per-world and repeats across worlds
     * ({@link StationCustodyRetrieval#owns}), then routes the eligibility decision through
     * {@link StationCustodyRetrieval#decide}: the clicked SOCKET's pile owner (relaxed by that
     * socket's own {@code Share.Reclaim}), and a NO-OP keyed toast while a session is ACTIVELY
     * working that station - the session owns its own input for the whole duration of a program
     * run; yanking materials out from under a running Consume step would either silently short a
     * cycle or race the session's own auto-return on its next stop. On success: hands THAT
     * socket's pile back to the presser through {@link #handBackToOwner} (the same
     * inventory-first/drop-at-block engine every give-back uses), despawns that socket's display,
     * removes the pile (and the stash once its last pile is gone), and flips the block back to
     * its Empty custody state once nothing is left in it. Never throws.
     */
    public void retrieveCustody(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull Ref<EntityStore> targetEntity) {
        try {
            PlayerRef playerRef = PlayerAccess.playerRef(store, ref);
            if (playerRef == null) {
                return;
            }
            UUID playerUuid = playerRef.getUuid();
            UUID worldUuid = playerRef.getWorldUuid();
            if (playerUuid == null || worldUuid == null) {
                return;
            }
            NetworkId targetNetworkId = store.getComponent(targetEntity, NetworkId.getComponentType());
            if (targetNetworkId == null) {
                return;
            }
            // WORLD-SCOPED match (see StationCustodyRetrieval#owns): a network id comes from a
            // per-world counter that starts at 1 in every world, so an unscoped comparison can
            // resolve a prop in a DIFFERENT world and hand over its block's contents. The block key
            // already encodes the world uuid, so the presser's own prefix is the whole guard - and
            // because the display side map carries the id each prop was built with, this walk reads
            // no components at all.
            String worldPrefix = StationAnchors.worldPrefix(worldUuid.toString());
            int targetId = targetNetworkId.getId();
            String displayKey = null;
            for (Map.Entry<String, DisplayHandle> e : displayByBlock.entrySet()) {
                if (StationCustodyRetrieval.owns(e.getKey(), worldPrefix, e.getValue().networkId(), targetId)) {
                    displayKey = e.getKey();
                    break;
                }
            }
            // The composite key resolves THE SOCKET first (a prop is per socket), then the owner
            // check below runs against exactly that socket's pile.
            String blockKey = displayKey != null ? StationCustodyRetrieval.blockKeyOf(displayKey) : null;
            String socketId = displayKey != null ? StationCustodyRetrieval.socketIdOf(displayKey)
                    : StationCustodyClaim.MAIN_PILE;
            World world;
            try {
                world = WorldEvictors.worldOf(ref);
            } catch (Throwable t) {
                Log.fine("STATION retrieve could not resolve a world: " + t.getMessage());
                return;
            }
            StationCustodyClaim claim = custodyClaimAt(world, blockKey);
            // Doneness settle BEFORE deciding: an expired window collapses first, so an
            // overdue gather retrieves the settled Overdone items, never the vanished batch.
            if (claim != null) {
                settleDonenessAt(world, claim, commandBuffer, playerRef, ref);
            }
            boolean hasActiveSession = blockKey != null && sessionWorkingAt(blockKey);
            Custody claimCustody = null;
            StationAsset claimAsset = null;
            ActionResolver.ResolvedAction claimAction = null;
            if (claim != null) {
                claimAsset = StationCatalog.getInstance().getStation(claim.stationId);
                claimAction = claimAsset != null ? ActionResolver.resolve(claimAsset, claim.actionId) : null;
                claimCustody = claimAction != null ? claimAction.getCustody() : null;
            }
            // Per-socket reclaim right: the pile's own owner, relaxed by that socket's
            // Share.Reclaim (never by another socket's).
            boolean shareReclaim = claimCustody != null && socketShareReclaim(claimCustody, socketId);
            UUID pileOwner = claim != null ? claim.pileOwner(socketId) : null;
            boolean mayReclaim = claim != null
                    && StationCustody.canReclaim(shareReclaim,
                            pileOwner != null ? pileOwner : claim.ownerId, playerUuid);
            boolean pileNonEmpty = claim != null
                    && (!claim.isEmpty(socketId) || claim.uniqueStack(socketId) != null);
            StationCustodyRetrieval.Outcome outcome =
                    StationCustodyRetrieval.decide(claim != null, hasActiveSession, mayReclaim, pileNonEmpty);
            if (outcome == StationCustodyRetrieval.Outcome.RETRIEVE) {
                // The presser's own collect/gather gesture (maintainer directive, round-3 smoke):
                // fired BEFORE the give-back so the animation set still reflects what they were
                // holding when they reached for it, not whatever the retrieved stack just became.
                playCollectAnimation(store, ref);
                // Unattended accrual pays out to the GATHERER (decision 90), BEFORE the pile
                // leaves the stash - the presser earned the gather (Share.Reclaim already gated
                // who may), so the accrued cycles' rolls and contributions are theirs.
                grantAccruedAtGather(world, claim, List.of(socketId), store, ref, playerRef, commandBuffer);
                List<ItemStack> pileStacks = claim.toItemStacks(socketId);
                // Gathering the WINDOWED pile before expiry clears its ready window (the batches
                // key leaves with the pile; the start stamp is cleared here) - the block then
                // resets to Loaded/Empty per whatever remains.
                boolean gatheredWindowed = claim.donenessWindowStart() != null
                        && socketId.equals(claim.donenessWindowSocketId());
                claim.removePile(socketId);
                if (gatheredWindowed) {
                    claim.clearDonenessWindowStamp();
                }
                despawnDisplay(blockKey, socketId, commandBuffer);
                if (!claim.hasAnyPile()) {
                    removeOrDemoteStashAt(world, claim.blockX, claim.blockY, claim.blockZ);
                    despawnDisplay(blockKey, commandBuffer);
                } else {
                    claim.markDirty();
                }
                List<ItemStack> landed = handBackToOwner(commandBuffer, store, ref, pileStacks,
                        claim.blockX, claim.blockY, claim.blockZ);
                if (claimCustody != null) {
                    try {
                        // Resting-state reset per what remains: Empty when nothing is left,
                        // Ready/Overdone when another pile still wears the window/mark, else
                        // Loaded.
                        setBlockState(world, claim.blockX, claim.blockY, claim.blockZ,
                                StationDoneness.restingStateName(claimCustody.getStates(),
                                        claim.totalQuantity() > 0,
                                        claim.donenessWindowStart() != null
                                                && claim.donenessWindowSocketId() != null,
                                        claim.anyDonenessOverdoneMarked()));
                    } catch (Throwable t) {
                        Log.fine("STATION retrieve block-state flip failed: " + t.getMessage());
                    }
                }
                if (!landed.isEmpty()) {
                    // What landed is counted on the shared HUD's item rows and sounds like a pickup
                    // from the block; nothing about it reaches the notification feed. The generic
                    // toast below is reached only when EVERY stack dropped (landed stays empty) - a
                    // PARTIAL drop (some stacks landed, one or more overflowed to the block) counts
                    // what landed and gives no separate notice for the dropped remainder; "you
                    // picked it up" would still be a lie for something sitting on the ground, so
                    // that gap is accepted rather than mixing both shapes.
                    notifyRetrieved(store, ref, playerRef, landed, claim.blockX, claim.blockY, claim.blockZ);
                } else {
                    toast(playerRef, RpgMsg.tr("ui.station.retrieve.done"));
                }
            }
            String key = retrieveOutcomeKey(outcome);
            if (key != null && claim != null) {
                // A denial answers through the one refusal seam like any station press; decide()
                // only denies over a found claim, so the claim names the block and the action.
                StationRefusals.Press press = StationRefusals.press(store, ref, playerRef, claim.stationId,
                        claim.blockX, claim.blockY, claim.blockZ).world(world).action(claimAction);
                if (claimAsset != null) {
                    press.station(claimAsset);
                }
                press.refuse(key);
            }
        } catch (Throwable t) {
            Log.warn("STATION custody retrieve failed: " + t.getMessage(), t);
        }
    }

    /**
     * The native player COLLECT/gather gesture clip fired on a successful custody retrieval - the
     * engine's own reach-out pose, {@code Characters/Animations/Default/Interact.blockyanim}
     * (third person) / {@code Interact_FPS.blockyanim} (first person).
     *
     * <p><b>Why {@code "Interact"}:</b> the engine ships NO clip literally named Collect/Gather/
     * Pickup - enumerating every animation key across all 38 {@code ItemPlayerAnimations} catalogs
     * ({@code HytaleAssets/Server/Item/Animations/*.json}) turns up none, and the {@code Collector}
     * types in the interaction package are codec collection helpers, not animations.
     * {@code "Interact"} is the reach-out gesture native interactions themselves use for exactly
     * this shape of moment (22 {@code Effects.ItemAnimationId: "Interact"} sites across the vanilla
     * interaction assets, e.g. {@code Item/Interactions/Crops/Seed_Place.json} and the door set),
     * and it is present in the item-agnostic {@code Default}/{@code Item}/{@code Block} catalogs, so
     * it resolves whatever the presser happens to be holding.
     *
     * <p>An ENGINE constant, deliberately not authored content (this is one fixed engine gesture,
     * not a per-station knob): retune by editing this one line, or set it {@code null}/blank to
     * disable the gesture entirely.
     */
    @Nullable
    private static final String COLLECT_ANIMATION_CLIP = "Interact";

    /**
     * Plays {@link #COLLECT_ANIMATION_CLIP} on the RETRIEVING player's own {@code Action} slot -
     * the same mechanism {@code StationHoldController#playActionSwing} rides (the currently HELD
     * item's own {@code ItemPlayerAnimations} clip set, falling back to the engine's item-agnostic
     * {@code Default} set for an empty hand or an item with no set), with {@code sendToSelf=true}
     * so the presser sees their OWN gesture and not just the bystanders.
     *
     * <p>Fully try-guarded and fire-and-forget: a missing player component, an unreadable hotbar,
     * or any throw degrades to no gesture at all, never to a failed retrieval. Called ONLY from
     * {@link #retrieveCustody}'s {@code RETRIEVE} branch, so every denial/no-op path is untouched.
     * The animation is a network packet (not a component mutation), so it correctly routes through
     * the live {@code store}, exactly as {@code StationHoldController}'s two animation calls do.
     */
    private static void playCollectAnimation(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref) {
        String clip = COLLECT_ANIMATION_CLIP;
        if (clip == null || clip.isBlank()) {
            return;
        }
        try {
            Player player = store.getComponent(ref, Player.getComponentType());
            ItemStack held = player != null ? PlayerAccess.activeHotbarItem(player) : null;
            Item item = held != null ? held.getItem() : null;
            String itemAnimationsId = item != null ? item.getPlayerAnimationsId() : null;
            if (itemAnimationsId == null || itemAnimationsId.isBlank()) {
                itemAnimationsId = ItemPlayerAnimations.DEFAULT_ID;
            }
            AnimationUtils.playAnimation(ref, AnimationSlot.Action, itemAnimationsId, clip, true, store);
        } catch (Throwable t) {
            Log.fine("STATION retrieve collect animation failed: " + t.getMessage());
        }
    }

    /**
     * The retrieve-toast key for a denial outcome; {@code RETRIEVE}'s own feedback is handled
     * inline in {@link #retrieveCustody} (round-5's native-pickup-mimic notification, or the
     * plain done toast when nothing landed in inventory) - never double-toast here.
     */
    @Nullable
    private static String retrieveOutcomeKey(@Nonnull StationCustodyRetrieval.Outcome outcome) {
        return switch (outcome) {
            case BUSY -> "ui.station.retrieve.busy";
            case NOT_OWNER -> "ui.station.occupied";
            case RETRIEVE, UNKNOWN_TARGET, NOTHING_TO_RETRIEVE -> null;
        };
    }

    /**
     * The "block broken" custody path ({@link StationCustodyBreakSystem}, covering the player
     * break AND the environment break - explosions and physics fire
     * {@code EnvironmentBreakBlockEvent} INSTEAD of {@code BreakBlockEvent}, and a stash must
     * never be left under a destroyed block either way; no session required - a player can place
     * input then walk away before ever pressing F again). Drops everything at the block ONCE,
     * removes the block's stash, and despawns its display; no-ops when no stash of ours stands
     * there (including the common case where a session's own {@link #stop} already handed it back
     * via its heartbeat's block-gone check on the same or a following tick - the stash removal is
     * the idempotency gate, whichever path removes it first owns the hand-back).
     *
     * <p>The display despawn runs even for an EMPTY claim, deliberately - a block can carry a live
     * display prop with ZERO items left (a Consume step drained it to empty mid-session, but the
     * session had not yet stopped when the block broke), and this is the last path that will ever
     * see that block's handle, so it must be the one to despawn the prop or the entity leaks.
     */
    void onCustodyBlockBroken(@Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commandBuffer,
            @Nonnull String blockKey, int x, int y, int z) {
        // The broken block is no longer a discoverable station block (scope-2 wave 3, gate m4),
        // nor an unattended-capable one - a destroyed station's accrual is forfeit with its stash,
        // like its doneness window.
        knownStationBlocks.remove(blockKey);
        unattendedIndex.evictBlock(blockKey);
        // FIRST: drop the broken block's OWN custody at the block (design 2.6's "broken block's
        // custody drops at that block"), removing the stash so a following ANCHOR_LOST stop's
        // anchor sweep does not also try to return it to inventory (mutually exclusive by removal).
        World world = null;
        try {
            world = WorldEvictors.worldOf(store);
        } catch (Throwable t) {
            Log.fine("STATION break handler could not resolve a world: " + t.getMessage());
        }
        StationCustodyClaim claim = custodyClaimAt(world, x, y, z);
        if (claim != null && world != null) {
            removeStashAt(world, x, y, z);
            if (!claim.isEmpty()) {
                dropCustodyAtBlock(commandBuffer, store, x, y, z, claim.toItemStacks());
            }
        }
        despawnDisplay(blockKey, commandBuffer);
        // THEN: if this block was a REMOTE anchor of a live session, stop it gracefully - its OTHER
        // anchors auto-return + its in-flight iteration refunds through the one stop() funnel.
        stopSessionOwningAnchor(blockKey, store, commandBuffer);
    }

    /**
     * Stops the session that CLAIMED {@code blockKey} as a REMOTE anchor (design 2.6's ANCHOR_LOST):
     * resolves the owner via the generalized {@link #byBlock} map and stops with
     * {@link StopReason#ANCHOR_LOST}. A no-op when the block is the session's PRIMARY block (the
     * heartbeat's block-gone check owns that, {@link StopReason#STATION_GONE}) or nothing claims it.
     */
    private void stopSessionOwningAnchor(@Nonnull String blockKey, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        UUID owner = byBlock.get(blockKey);
        if (owner == null) {
            return;
        }
        StationSession s = byPlayer.get(owner);
        if (s == null || s.stopped.get() || blockKey.equals(s.blockKey)) {
            return;
        }
        if (s.anchorBlocks.containsValue(blockKey)) {
            stop(s, StopReason.ANCHOR_LOST, store, commandBuffer);
        }
    }

    /**
     * Drops {@code stacks} at the block's center via the shared {@link ItemDropUtil} sink, the
     * station's one world-drop mechanism: the loot pass ({@code loot.StationLootEngine}) reaches the
     * same sink as the ground of ziggfreed-common's {@code loot.GroundSpillSinks} rather than
     * re-deriving it. Pass the live {@code commandBuffer} from any in-tick caller - see
     * {@link #handBackToOwner} for what a {@code null} there costs.
     */
    private static void dropCustodyAtBlock(@Nullable CommandBuffer<EntityStore> commandBuffer,
            @Nullable Store<EntityStore> store, int x, int y, int z,
            @Nonnull List<ItemStack> stacks) {
        ItemDropUtil.dropAtBlock(commandBuffer, store, x, y, z, stacks);
    }

    /**
     * Flips the block at {@code (x,y,z)} to {@code custody}'s Empty/Loaded state. A flip swaps the
     * block to that state's own variant, so everything the state authors comes on with it and the
     * previous state's stops: its texture, its model animation, its light, its looping ambient sound
     * and its particles, as well as its interaction hint. A null {@link Custody#getStates()} means
     * no flip at all, custody still working mechanically (a no-op here). Guarded exactly like the
     * kweebec shrine precedent: a block that is gone, or that never authored the named state,
     * no-ops (retried naturally on the next interaction).
     */
    private static void flipCustodyState(@Nonnull World world, int x, int y, int z, @Nonnull Custody custody,
            boolean toLoaded) {
        Custody.States states = custody.getStates();
        if (states == null) {
            return;
        }
        setBlockState(world, x, y, z, toLoaded ? states.getLoaded() : states.getEmpty());
    }

    /**
     * The ONE block-interaction-state write in this engine (extracted from
     * {@link #flipCustodyState} so the Working flip below shares the exact same guards rather than
     * re-deriving them): a null/blank name, a block that is gone, or a name the block's own
     * {@code State.Definitions} never authored all no-op (a state variant is a DISTINCT generated
     * BlockType key - an unauthored name has nothing to resolve to). Returns {@code true} only when
     * the write actually went through, so a caller can decide whether to REMEMBER the flip. The
     * current-block read and the write both go through ziggfreed-common's {@code BlockOps}, the
     * library's one raw-block-IO seam.
     */
    private static boolean setBlockState(@Nonnull World world, int x, int y, int z, @Nullable String stateName) {
        if (stateName == null || stateName.isBlank()) {
            return false;
        }
        try {
            ChunkStore chunkStore = world.getChunkStore();
            String blockTypeId = BlockOps.blockItemIdAt(chunkStore, x, y, z);
            BlockType bt = blockTypeId != null ? BlockType.getAssetMap().getAsset(blockTypeId) : null;
            if (bt == null || bt.getData() == null || bt.getBlockForState(stateName) == null) {
                return false;
            }
            return BlockOps.setInteractionState(chunkStore, x, y, z, stateName, false);
        } catch (Throwable t) {
            Log.fine("STATION block state flip to '" + stateName + "' failed: " + t.getMessage());
            return false;
        }
    }

    // ==================== The actively-working block state (Custody.States.Working) ====================

    /**
     * Puts the block a work step runs AT into its {@code Custody.States.Working} look, for as long
     * as that work is genuinely running there. The semantic is "actively working", NOT "has input in
     * it" - the cooking fire's burning look lives on this state, so raw fish sitting on a cold fire
     * leaves it unlit until the cook beat begins.
     *
     * <p>Covers BOTH altitudes with one call, because it resolves through the SAME
     * {@link #anchorBlockKeyFor} the step phases already use: an absent/{@code "Self"} anchor is the
     * primary station block (the cooking fire's own plain-F convert loop), any other id is the
     * claimed remote anchor (the cutting board's fish program lighting the fire it walked to).
     *
     * <p>IDEMPOTENT per block AND state name: re-entering the SAME block under the SAME name never
     * re-writes the state, so the implicit convert program (one working step re-dispatched every
     * cycle) holds a steady look instead of flickering once per cycle; re-entering it under a
     * DIFFERENT name (a step's own {@code State}, a deeper look of one ritual) re-flips the block
     * in place, never through the resting look in between. Entering a DIFFERENT block exits the
     * previous one first, so at most one block per player is ever left working. A no-op when the
     * resolved {@code Custody} authors no {@code States} at all - every pre-knob station is
     * byte-identical.
     */
    void enterWorkingState(@Nonnull StationSession s, @Nullable String anchorId) {
        enterWorkingState(s, anchorId, null);
    }

    /**
     * As {@link #enterWorkingState(StationSession, String)}, under {@code stepState} when a step
     * authors its own {@code State} (null wears the custody's {@code Working} name). A step state
     * needs the custody's {@code States} group (the exit reads the resting look off it), and the
     * name must exist in the block's own definitions, or the flip is a silent no-op.
     */
    void enterWorkingState(@Nonnull StationSession s, @Nullable String anchorId, @Nullable String stepState) {
        String blockKey = anchorBlockKeyFor(s, anchorId);
        if (blockKey == null) {
            return;
        }
        Custody custody = anchorCustody(s, anchorId, c -> c.getStates() != null, false);
        Custody.States states = custody != null ? custody.getStates() : null;
        String stateName = workingStateName(states, stepState);
        WorkingFlip live = workingByPlayer.get(s.playerUuid);
        WorkingMove move = workingMove(live != null ? live.blockKey() : null, live != null ? live.stateName() : null,
                blockKey, stateName);
        if (move == WorkingMove.KEEP) {
            return;
        }
        if (move == WorkingMove.REFLIP) {
            // The same block, a different name: re-flip in place (no exit, so the resting look
            // never shows between two beats of one ritual).
            World world = sessionWorld(s);
            if (world != null && setBlockState(world, live.x(), live.y(), live.z(), stateName)) {
                workingByPlayer.put(s.playerUuid, new WorkingFlip(blockKey, anchorId, live.x(), live.y(), live.z(),
                        stateName));
            }
            return;
        }
        exitWorkingState(s);
        if (move == WorkingMove.EXIT) {
            return;
        }
        int[] coords = anchorCoords(s, anchorId, blockKey);
        if (coords == null) {
            return;
        }
        World world = sessionWorld(s);
        if (world == null) {
            return;
        }
        if (setBlockState(world, coords[0], coords[1], coords[2], stateName)) {
            workingByPlayer.put(s.playerUuid, new WorkingFlip(blockKey, anchorId, coords[0], coords[1], coords[2],
                    stateName));
        }
    }

    /** What entering a work beat does to the block this player's session has working, as {@link #workingMove} decides it. */
    enum WorkingMove {
        /** Nothing: the same block already wears this state, or the beat names none while it is working. */
        KEEP,
        /** The same block, a different state name: flip it in place, never through the resting look. */
        REFLIP,
        /** Another block (or none) was working and the beat names a state: take the old one out, flip the new one. */
        ENTER,
        /** Another block (or none) was working and the beat names no state: only take the old one out. */
        EXIT
    }

    /**
     * PURE, {@link #enterWorkingState}'s decision: {@code liveBlockKey} / {@code liveStateName} are
     * the block this player's session left working and the state it wears (both null when none),
     * {@code blockKey} the block the beat works at and {@code stateName} the state it wears
     * ({@link #workingStateName}, null for none). The same block under the same name (without
     * regard to case) is kept, so the implicit convert program holds a steady look; the same block
     * under a DIFFERENT name re-flips in place, which is how a ritual's beat moves the block from
     * {@code Working} to {@code Drawing}.
     */
    @Nonnull
    static WorkingMove workingMove(@Nullable String liveBlockKey, @Nullable String liveStateName,
            @Nonnull String blockKey, @Nullable String stateName) {
        if (liveBlockKey != null && liveBlockKey.equals(blockKey)) {
            return stateName == null || stateName.equalsIgnoreCase(liveStateName) ? WorkingMove.KEEP : WorkingMove.REFLIP;
        }
        return stateName == null ? WorkingMove.EXIT : WorkingMove.ENTER;
    }

    /**
     * PURE: the state a work beat wears. A step's own {@code State} when it authors one and the
     * custody authors {@code States} (the exit needs that group for the resting look), else the
     * custody's {@code Working} name, else null (no flip at all).
     */
    @Nullable
    static String workingStateName(@Nullable Custody.States states, @Nullable String stepState) {
        if (states == null) {
            return null;
        }
        if (stepState != null && !stepState.isBlank()) {
            return stepState;
        }
        return states.getWorking() != null && !states.getWorking().isBlank() ? states.getWorking() : null;
    }

    /**
     * Takes whatever block this player's session left in its Working look back OUT of it - to its
     * RESTING look ({@link StationDoneness#restingStateName}: {@code Loaded} when a custody claim
     * still stands there, {@code Ready} under an open doneness window, {@code Overdone} over a
     * collapsed pile, else {@code Empty}). Idempotent (a
     * session with no live flip no-ops), so it can be called freely from every "work is no longer
     * running here" moment: the step engine calls it on entering any non-working step and on
     * entering a {@code Walk} phase, and {@link #stop} calls it unconditionally so EVERY exit path
     * (re-press, crouch, walk-off, tool changed, damage, death, disconnect, world change, shutdown,
     * {@code RITUAL_COMPLETE}, {@code INPUTS_EXHAUSTED}, {@code ANCHOR_LOST}, {@code PATH_BLOCKED},
     * {@code STEP_FAILED}, ...) darkens it - a step-program failure reaches {@link #stop} through
     * {@code dispatchProgram}'s Failed branch, so no reason needs its own hook here.
     */
    void exitWorkingState(@Nonnull StationSession s) {
        WorkingFlip flip = workingByPlayer.remove(s.playerUuid);
        if (flip == null) {
            return;
        }
        Custody custody = anchorCustody(s, flip.anchorId(), c -> c.getStates() != null, false);
        if (custody == null) {
            return;
        }
        // A gone entity (disconnect/shutdown) has no world to write through: the flip is dropped
        // here and the block is left wearing its Working look until the next interaction, where
        // toggle()'s self-heal settles it against the block's persisted stash (a non-empty stash
        // keeps Loaded correct, an empty one resets to Empty).
        World world = sessionWorld(s);
        if (world == null) {
            return;
        }
        StationCustodyClaim claim = custodyClaimAt(world, flip.x(), flip.y(), flip.z());
        // The RESTING look for whatever the claim holds: Empty, Loaded, a waiting batch's Ready
        // (open doneness window), or a collapsed pile's Overdone.
        setBlockState(world, flip.x(), flip.y(), flip.z(),
                StationDoneness.restingStateName(custody.getStates(),
                        claim != null && claim.totalQuantity() > 0,
                        claim != null && claim.donenessWindowStart() != null
                                && claim.donenessWindowSocketId() != null,
                        claim != null && claim.anyDonenessOverdoneMarked()));
    }

    /** This session's world, or {@code null} when its entity is gone (a shutdown/disconnect stop). */
    @Nullable
    private static World sessionWorld(@Nonnull StationSession s) {
        if (s.ref == null || !s.ref.isValid()) {
            return null;
        }
        try {
            return WorldEvictors.worldOf(s.ref);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ==================== The doneness ready window (decision 87/88) ====================
    //
    // A produced batch landing in a custody pile under a resolved Doneness.ReadyMs opens ONE
    // ready window per stash, recorded on persisted GAME-TIME leaves (see StationCustodyClaim's
    // doneness accessors), and every touch point that already reads the stash settles it LAZILY
    // through the ONE settleDoneness core below: the toggle/placement first touch, press-F
    // retrieval, the engaged session's throttled heartbeat, and the unattended pass's per-block
    // settle. Game time stands still while the server is down, so an outage cooks and burns
    // nothing.

    /** How often an ENGAGED session's heartbeat re-checks its primary block's open window (wall-clock throttle). */
    static final long DONENESS_SETTLE_MS = 1000L;

    /**
     * The world's current GAME time in epoch milliseconds ({@code WorldTimeResource.getGameTime()},
     * the same clock the native processing bench elapses against), or {@code null} when the world
     * or its time resource cannot answer - every doneness operation then no-ops rather than
     * guessing against wall clock.
     */
    @Nullable
    static Long gameTimeMs(@Nullable World world) {
        if (world == null) {
            return null;
        }
        try {
            WorldTimeResource time = world.getEntityStore().getStore()
                    .getResource(WorldTimeResource.getResourceType());
            Instant gameTime = time != null ? time.getGameTime() : null;
            return gameTime != null ? gameTime.toEpochMilli() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * The RECIPE-level resolved {@code Doneness} of the claim's own committed action (the same
     * station/action provenance every other claim read uses - never the toucher's selection), or
     * null when none is authored. This is what the generic touch points settle against; a caller
     * that knows a specific CONVERSION resolves {@code Doneness.resolve(row, recipe)} itself and
     * hands the fold to {@link #settleDoneness} directly.
     */
    @Nullable
    private static StationAsset.Doneness donenessForClaim(@Nonnull StationCustodyClaim claim) {
        StationAsset asset = StationCatalog.getInstance().getStation(claim.stationId);
        if (asset == null) {
            return null;
        }
        StationAsset.Recipe recipe = ActionResolver.resolve(asset, claim.actionId).getRecipe();
        return recipe != null ? StationAsset.Doneness.resolve(null, recipe.getDoneness()) : null;
    }

    /** The claim's committed action's {@code Custody} group (the block's own state vocabulary), or null. */
    @Nullable
    private static Custody custodyOfClaim(@Nonnull StationCustodyClaim claim) {
        StationAsset asset = StationCatalog.getInstance().getStation(claim.stationId);
        return asset != null ? ActionResolver.resolve(asset, claim.actionId).getCustody() : null;
    }

    /** The claim's occupancy block key ({@code "<worldUuid>:<x>:<y>:<z>"}), or null when the world has no uuid. */
    @Nullable
    private static String claimBlockKey(@Nonnull World world, @Nonnull StationCustodyClaim claim) {
        try {
            UUID worldUuid = world.getWorldConfig().getUuid();
            return worldUuid != null
                    ? StationAnchors.blockKey(worldUuid.toString(), claim.blockX, claim.blockY, claim.blockZ)
                    : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** True while any live session's Working flip currently holds {@code blockKey} (the Working look wins there). */
    private boolean blockHeldWorking(@Nullable String blockKey) {
        if (blockKey == null) {
            return false;
        }
        for (WorkingFlip flip : workingByPlayer.values()) {
            if (blockKey.equals(flip.blockKey())) {
                return true;
            }
        }
        return false;
    }

    /**
     * The live session working {@code blockKey} (primary block or claimed anchor), or null. The
     * same two-step walk {@link #sessionWorkingAt} runs, answering the session itself - what the
     * doneness moments ride when someone IS engaged at the block.
     */
    @Nullable
    private StationSession sessionAt(@Nonnull String blockKey) {
        UUID occupant = byBlock.get(blockKey);
        if (occupant != null) {
            StationSession s = byPlayer.get(occupant);
            if (s != null && !s.stopped.get()) {
                return s;
            }
        }
        for (StationSession s : byPlayer.values()) {
            if (!s.stopped.get()
                    && (blockKey.equals(s.blockKey) || s.anchorBlocks.containsValue(blockKey))) {
                return s;
            }
        }
        return null;
    }

    /** The claim's committed action's own authored {@code Moments} entry for {@code momentId} (canonical lowercase keys), or null. */
    @Nullable
    private static Presentation claimActionMoment(@Nonnull StationCustodyClaim claim, @Nonnull String momentId) {
        StationAsset asset = StationCatalog.getInstance().getStation(claim.stationId);
        if (asset == null) {
            return null;
        }
        Map<String, Presentation> moments = ActionResolver.resolve(asset, claim.actionId).getMoments();
        return moments != null ? moments.get(momentId) : null;
    }

    /**
     * {@code Produce.To:"Custody"} committed one whole batch (called ONCE per committed produce
     * PHASE, never per item): when the session's resolved {@code Doneness} authors a ready window,
     * (re)stamp the window's game-time start on the receiving stash and count the batch on
     * {@code socketId}'s pile (a multi-socket phase's window sits on its FIRST produced socket).
     * A FRESH open (the first batch) additionally flips the block to {@code States.Ready} (unless
     * a work step is actively holding it in its Working look - the resting flip shows Ready at the
     * next stop instead), fires the {@code Ready} moment through the session's own cue queue, and
     * toasts the worker; a later batch while the window is open re-stamps the clock silently
     * ("stirring the pot" - the whole pile's window measures time since the LAST batch landed).
     */
    void noteCustodyProduce(@Nonnull StationSession s, @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nullable String anchorId,
            @Nullable String socketId) {
        StationAsset.Doneness doneness = s.doneness;
        if (socketId == null || doneness == null || !doneness.hasReadyWindow()) {
            return;
        }
        String blockKey = anchorBlockKeyFor(s, anchorId);
        int[] coords = blockKey != null ? anchorCoords(s, anchorId, blockKey) : null;
        World world = sessionWorld(s);
        Long nowGame = gameTimeMs(world);
        if (coords == null || nowGame == null) {
            return;
        }
        StationCustodyClaim claim = custodyClaimAt(world, coords[0], coords[1], coords[2]);
        if (claim == null) {
            return;
        }
        int batches = claim.noteDonenessBatch(socketId, nowGame);
        claim.markDirty();
        if (batches != 1) {
            return;
        }
        Custody custody = anchorCustody(s, anchorId, c -> c.getStates() != null, false);
        Custody.States states = custody != null ? custody.getStates() : null;
        if (states != null && states.getReady() != null && !states.getReady().isBlank()
                && !blockHeldWorking(blockKey)) {
            setBlockState(world, coords[0], coords[1], coords[2], states.getReady());
        }
        emitMoment(store, s, StationFlairs.MOMENT_READY, null,
                new Vector3d(coords[0] + 0.5, coords[1] + 0.5, coords[2] + 0.5));
        toast(s.playerRef, RpgMsg.tr("ui.station.output_ready"));
    }

    /**
     * The piles a present-player stop hands back: the stopping player's OWN piles, MINUS a pile
     * under an OPEN doneness ready window (the D38 window case: the produced batch belongs to the
     * pile and the window keeps running - it is world state now, gathered later or expiring where
     * it stands; a stop must neither refund it nor duplicate it). Pure over the claim record, so
     * the rule is pinned without a live server; both hand-back paths ({@code returnCustody} and
     * the anchor sweep) read it.
     */
    @Nonnull
    static List<String> pilesToHandBack(@Nonnull StationCustodyClaim claim, @Nonnull UUID player) {
        List<String> owned = new ArrayList<>(claim.pileIdsOwnedBy(player));
        String windowed = claim.donenessWindowStart() != null ? claim.donenessWindowSocketId() : null;
        if (windowed != null) {
            owned.remove(windowed);
        }
        return owned;
    }

    /** {@link #settleDoneness} resolving the claim's own recipe-level doneness - the generic touch-point form. */
    boolean settleDonenessAt(@Nonnull World world, @Nullable StationCustodyClaim claim,
            @Nullable CommandBuffer<EntityStore> commandBuffer, @Nullable PlayerRef toucher,
            @Nullable Ref<EntityStore> toucherRef) {
        return claim == null ? false
                : settleDoneness(world, claim, donenessForClaim(claim), commandBuffer, toucher, toucherRef);
    }

    /**
     * The ONE lazy window-settle core (decision 87): every touch point that reads a stash calls
     * this (directly or via {@link #settleDonenessAt}) BEFORE acting on the contents, and the
     * unattended pass calls the same function with its own resolved fold. Cheap when nothing is
     * open (one persisted-leaf read). When the open window's game-time elapsed has reached the
     * resolved {@code ReadyMs} (boundary-exact: {@code elapsed >= ReadyMs} settles), the windowed
     * pile's whole counted tally collapses to the authored {@code Overdone} entries scaled by the
     * produced-batch count (the pile's owner and {@code Unique} stack untouched; no other pile is
     * touched), the window clears, the block flips to its {@code States.Overdone} resting look
     * (unless a work step actively holds it), the pile's display prop despawns (it respawns from
     * the settled contents on the next touch), the {@code Overdone} moment fires - through an
     * engaged session's cue queue when one is working the block, else immediately at the block
     * like a structure moment - and the toucher (when known) gets the overdone toast.
     *
     * <p>A window whose content no longer resolves a ready window (the recipe changed) closes
     * silently; a purely-presentational window (no valid {@code Overdone} entry) never settles and
     * clears only at gather. Returns {@code true} only when an expired window actually collapsed.
     */
    boolean settleDoneness(@Nonnull World world, @Nullable StationCustodyClaim claim,
            @Nullable StationAsset.Doneness resolved, @Nullable CommandBuffer<EntityStore> commandBuffer,
            @Nullable PlayerRef toucher, @Nullable Ref<EntityStore> toucherRef) {
        if (claim == null || claim.donenessWindowStart() == null) {
            return false;
        }
        long start = claim.donenessWindowStart();
        String socketId = claim.donenessWindowSocketId();
        if (socketId == null) {
            // A stale stamp with no keyed pile (a gathered pile, a demoted stash): self-heal it.
            claim.clearDonenessWindowStamp();
            claim.markDirty();
            return false;
        }
        if (resolved == null || !resolved.hasReadyWindow()) {
            // The content changed under an open window (the recipe no longer authors one): close
            // it silently rather than hold a Ready look nothing can ever settle.
            claim.clearDonenessWindow();
            claim.markDirty();
            return false;
        }
        List<Ingredient> degradable = StationDoneness.degradableOverdone(resolved);
        if (degradable.isEmpty()) {
            // Purely presentational: the Ready look and moment, nothing ever degrades; the window
            // clears at gather.
            return false;
        }
        Long nowGame = gameTimeMs(world);
        if (nowGame == null || !StationDoneness.expired(start, nowGame, resolved.getReadyMs())) {
            return false;
        }
        int batches = claim.donenessBatches(socketId);
        claim.settleDonenessOverdone(socketId, StationDoneness.overdoneReplacement(degradable, batches));
        claim.markDirty();
        String blockKey = claimBlockKey(world, claim);
        Custody custody = custodyOfClaim(claim);
        if (custody != null && !blockHeldWorking(blockKey)) {
            setBlockState(world, claim.blockX, claim.blockY, claim.blockZ,
                    StationDoneness.restingStateName(custody.getStates(), claim.totalQuantity() > 0,
                            false, claim.anyDonenessOverdoneMarked()));
        }
        // The prop over the pile now renders the wrong item: drop it and let the standing
        // first-touch respawn rebuild it from the settled contents.
        despawnDisplay(blockKey, socketId, commandBuffer);
        StationSession engaged = blockKey != null ? sessionAt(blockKey) : null;
        Vector3d pos = new Vector3d(claim.blockX + 0.5, claim.blockY + 0.5, claim.blockZ + 0.5);
        if (engaged != null) {
            try {
                emitMoment(world.getEntityStore().getStore(), engaged, StationFlairs.MOMENT_OVERDONE, null, pos);
            } catch (Throwable t) {
                Log.fine("STATION overdone moment emission failed: " + t.getMessage());
            }
        } else {
            playPresentationAt(world, toucher, toucherRef,
                    claimActionMoment(claim, StationFlairs.MOMENT_OVERDONE),
                    claim.blockX, claim.blockY, claim.blockZ);
        }
        if (toucher != null) {
            toast(toucher, RpgMsg.tr("ui.station.output_overdone"));
        }
        return true;
    }

    // ==================== Unattended processing (decision 90) ====================
    //
    // A custody-loaded station whose committed action authors Work.Unattended keeps settling its
    // conversions while nobody is engaged: the throttled per-world pass below visits every indexed
    // stash block, analytically settles floor(min(elapsedGameTime, CatchUpMaxMs) / cycleMs) cycles
    // clamped by inputs, custody room and MaxCycles - TRANSFORM ONLY (Consume+Produce through the
    // pure cores; no rolls, no commands, no moments beyond block-state flips and the doneness
    // stamping) - and accrues the settled count on the produce pile. Whoever GATHERS that pile is
    // paid the accrued cycles' rolls and contributions with every factor resolved against THEM
    // (grantAccruedAtGather), and StationUnattendedGatheredEvent carries the batch to consumers.
    // The math lives in StationUnattended (pure); the index in UnattendedIndex (volatile,
    // hydrate-rebuilt); this section is the impure orchestration only.

    /**
     * The per-world unattended pass, riding the frame drain OUTSIDE the session early-return
     * (its whole point is stations working with no session live). Throttled to
     * {@code Limits.UnattendedIntervalMs} (default 1000ms) per world; each run first HYDRATES
     * (walks loaded chunk sections the index has not visited, seeding the block index, the
     * display props and the resting block states from the persisted stashes - the walk that
     * retires the old first-touch-only prop respawn), then VISITS every indexed block and settles
     * it. Never throws into the drain.
     */
    private void tickUnattended(@Nonnull World world, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        try {
            long now = System.currentTimeMillis();
            Long next = unattendedNextRunAtMs.get(world);
            if (next != null && now < next) {
                return;
            }
            RpgStationsSettingsAsset.Limits l = limits();
            long interval = l != null ? l.effectiveUnattendedIntervalMs()
                    : RpgStationsSettingsAsset.Limits.DEFAULT_UNATTENDED_INTERVAL_MS;
            unattendedNextRunAtMs.put(world, now + interval);
            String worldUuid = worldUuidTextOf(world);
            if (worldUuid == null) {
                return;
            }
            String worldPrefix = StationAnchors.worldPrefix(worldUuid);
            hydrateLoadedSections(world, worldPrefix, commandBuffer);
            visitUnattendedBlocks(world, worldPrefix, commandBuffer);
        } catch (Throwable t) {
            Log.warn("STATION unattended pass failed: " + t.getMessage());
        }
    }

    /** One stash block the hydrate walk found: its section marker plus its world coordinates. */
    private record HydratedStashBlock(@Nonnull String sectionKey, int x, int y, int z) {
    }

    /**
     * The bounded, incremental hydrate walk (the ruled fix for restart-orphaned state): iterate
     * this world's LOADED chunk sections through the first-party surface
     * ({@code Store#forEachChunk} over {@code ChunkSection.getComponentType()}, the exact
     * iteration the engine's own {@code SectionUnloadingSystem} runs), skip sections the index
     * already visited, and for each new one seed THREE things from its persisted stashes: the
     * unattended block index, the missing display props (under the per-pass
     * {@value #UNATTENDED_PROP_SPAWN_BUDGET} spawn budget), and the resting block states. At most
     * {@value #UNATTENDED_HYDRATE_SECTION_BUDGET} new sections per pass, so a freshly booted
     * server with thousands of loaded sections hydrates over a few passes instead of stalling
     * one. A section whose blocks could not all be processed (the prop budget ran out) is
     * re-armed for the next pass rather than marked done.
     *
     * <p>Stash discovery happens INSIDE the iteration but every block's processing is DEFERRED
     * until after it, so nothing mutates chunk components while the archetype walk runs.
     */
    private void hydrateLoadedSections(@Nonnull World world, @Nonnull String worldPrefix,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        if (!BlockStashes.isRegistered()) {
            return;
        }
        ChunkStore chunkStore = world.getChunkStore();
        Store<ChunkStore> accessor = chunkStore.getStore();
        List<HydratedStashBlock> found = new ArrayList<>();
        int[] sectionBudget = {UNATTENDED_HYDRATE_SECTION_BUDGET};
        accessor.forEachChunk(ChunkSection.getComponentType(), (archetypeChunk, chunkCommands) -> {
            for (int i = 0; i < archetypeChunk.size() && sectionBudget[0] > 0; i++) {
                ChunkSection section = archetypeChunk.getComponent(i, ChunkSection.getComponentType());
                if (section == null) {
                    continue;
                }
                int baseX = ChunkUtil.worldCoordFromLocalCoord(section.getX(), 0);
                int baseY = ChunkUtil.worldCoordFromLocalCoord(section.getY(), 0);
                int baseZ = ChunkUtil.worldCoordFromLocalCoord(section.getZ(), 0);
                String sectionKey = UnattendedIndex.sectionKey(worldPrefix, baseX, baseY, baseZ, ChunkUtil.BITS);
                if (unattendedIndex.isHydrated(sectionKey)) {
                    continue;
                }
                unattendedIndex.markHydrated(sectionKey);
                sectionBudget[0]--;
                Ref<ChunkStore> sectionRef = archetypeChunk.getReferenceTo(i);
                BlockStashes.forEachInSection(accessor, sectionRef, (lx, ly, lz, stash) ->
                        found.add(new HydratedStashBlock(sectionKey,
                                ChunkUtil.worldCoordFromLocalCoord(section.getX(), lx),
                                ChunkUtil.worldCoordFromLocalCoord(section.getY(), ly),
                                ChunkUtil.worldCoordFromLocalCoord(section.getZ(), lz))));
            }
        });
        int propBudget = UNATTENDED_PROP_SPAWN_BUDGET;
        for (int i = 0; i < found.size(); i++) {
            HydratedStashBlock block = found.get(i);
            if (propBudget <= 0) {
                // Out of prop budget: re-arm the remaining blocks' sections so the next pass
                // finishes what this one could not (belt-and-braces: a first touch still heals).
                for (int j = i; j < found.size(); j++) {
                    unattendedIndex.dropSection(found.get(j).sectionKey());
                }
                return;
            }
            propBudget -= hydrateStashBlock(world, worldPrefix, block, commandBuffer);
        }
    }

    /**
     * Seeds ONE hydrated stash block: index it when its committed action is unattended-capable,
     * respawn its missing display props from the persisted contents (returning how many spawned,
     * for the pass budget), and settle its resting block state. A stash that is not this mod's
     * (or records no claimable identity) seeds nothing.
     */
    private int hydrateStashBlock(@Nonnull World world, @Nonnull String worldPrefix,
            @Nonnull HydratedStashBlock block, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        StationCustodyClaim claim = custodyClaimAt(world, block.x(), block.y(), block.z());
        if (claim == null) {
            return 0;
        }
        String blockKey = worldPrefix + block.x() + ":" + block.y() + ":" + block.z();
        registerUnattendedIfCapable(blockKey, claim);
        int spawned = respawnDisplayIfMissing(claim, blockKey, commandBuffer);
        healRestingState(world, claim, blockKey);
        return spawned;
    }

    /**
     * The hydrate-time resting-state self-heal: a reloaded block wears the look its surviving
     * stash says it should (Loaded / Ready / Overdone / Empty), settled through the SAME
     * {@link StationDoneness#restingStateName} precedence every other resting flip uses. Skipped
     * while a live session works the block (the Working look wins) and for a claim whose action
     * authors no {@code Custody.States}. Never throws.
     */
    private void healRestingState(@Nonnull World world, @Nonnull StationCustodyClaim claim,
            @Nonnull String blockKey) {
        try {
            if (sessionWorkingAt(blockKey) || blockHeldWorking(blockKey)) {
                return;
            }
            Custody custody = custodyOfClaim(claim);
            if (custody == null || custody.getStates() == null) {
                return;
            }
            setBlockState(world, claim.blockX, claim.blockY, claim.blockZ,
                    StationDoneness.restingStateName(custody.getStates(), claim.totalQuantity() > 0,
                            claim.donenessWindowStart() != null && claim.donenessWindowSocketId() != null,
                            claim.anyDonenessOverdoneMarked()));
        } catch (Throwable t) {
            Log.fine("STATION resting-state heal failed at " + blockKey + ": " + t.getMessage());
        }
    }

    /**
     * The visit half of the pass: every indexed block in this world resolves its claim live and
     * settles. Lazy eviction is the unload story - the engine's section-unload teardown offers no
     * per-section event this mod can listen on for the common column-bound sections (only cubic
     * sections dispatch {@code SectionUnloadEvent}), so a visit that finds the section UNLOADED
     * evicts the block and re-arms the hydrate marker for its section: a later reload re-seeds
     * both. A visit that finds the section loaded but the stash GONE (gathered, broken) just
     * evicts. A block with a LIVE session is skipped whole - attended is the authority.
     */
    private void visitUnattendedBlocks(@Nonnull World world, @Nonnull String worldPrefix,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        List<String> blocks = unattendedIndex.blocksInWorld(worldPrefix);
        if (blocks.isEmpty()) {
            return;
        }
        ChunkStore chunkStore = world.getChunkStore();
        for (String blockKey : blocks) {
            int[] coords = StationAnchors.parseCoords(blockKey);
            if (coords == null) {
                unattendedIndex.evictBlock(blockKey);
                continue;
            }
            Ref<ChunkStore> sectionRef;
            try {
                sectionRef = chunkStore.getChunkSectionReferenceAtBlock(coords[0], coords[1], coords[2]);
            } catch (Throwable t) {
                sectionRef = null;
            }
            if (sectionRef == null || !sectionRef.isValid()) {
                unattendedIndex.evictBlock(blockKey);
                unattendedIndex.dropSection(UnattendedIndex.sectionKey(worldPrefix,
                        coords[0], coords[1], coords[2], ChunkUtil.BITS));
                continue;
            }
            StationCustodyClaim claim = custodyClaimAt(world, coords[0], coords[1], coords[2]);
            if (claim == null) {
                unattendedIndex.evictBlock(blockKey);
                continue;
            }
            if (!StationUnattended.shouldVisit(true, sessionWorkingAt(blockKey))) {
                continue;
            }
            settleUnattendedAt(world, blockKey, claim, commandBuffer);
        }
    }

    /**
     * ONE block's unattended settle: resolve the claim's committed action, verify it is still
     * unattended-capable (content can change under the index - then evict), run the analytic
     * transform through {@link StationUnattended#settle}, and finish the impure edges the pure
     * core cannot touch - the doneness settle and stamping (through the CONVERSION-level fold,
     * decision 87's conversion-over-recipe precedence), the display refresh, the resting/Ready
     * block state, and the one dirty mark. TRANSFORM ONLY: no rolls, no commands, no worker
     * moments - those accrue and pay at gather.
     */
    private void settleUnattendedAt(@Nonnull World world, @Nonnull String blockKey,
            @Nonnull StationCustodyClaim claim, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        try {
            StationAsset asset = StationCatalog.getInstance().getStation(claim.stationId);
            if (asset == null) {
                unattendedIndex.evictBlock(blockKey);
                return;
            }
            ActionResolver.ResolvedAction action = ActionResolver.resolve(asset, claim.actionId);
            StationAsset.Work work = action.getWork();
            StationAsset.Work.Unattended unattended = work != null ? work.getUnattended() : null;
            Custody custody = action.getCustody();
            if (unattended == null || !unattended.effectiveEnabled() || custody == null) {
                unattendedIndex.evictBlock(blockKey);
                return;
            }
            Long nowGame = gameTimeMs(world);
            if (nowGame == null) {
                return;
            }
            // An action with authored Steps or Anchors runs those attended-only (the ruled
            // posture; the validator says so at authoring time): only the implicit
            // recipe-conversion transform settles unattended. A Required BLOCK socket is world
            // state the settle depends on exactly as the attended heartbeat does (SOCKET_LOST):
            // with the pot gone the pit cooks nothing, expressed by handing the settle no
            // conversions - the clock then stamps forward and the backlog FORFEITS, the same
            // no-runnable-row posture an input-starved station gets, so re-mounting the block
            // never burst-pays. The doneness settle above already ran: a batch standing in its
            // pile keeps aging whatever happened to the socket block.
            StationAsset.Recipe recipe = action.getRecipe();
            StationAsset.Conversion[] conversions = null;
            boolean implicitOnly = effectiveProgramSteps(asset, action).isEmpty();
            if (recipe != null && implicitOnly
                    && requiredBlockSocketsStand(world, claim, custody.effectiveSockets())) {
                conversions = StationCatalog.getInstance()
                        .resolvedConversions(asset, action.getActionId(), recipe);
            }

            // Doneness settles FIRST, against the CONVERSION-level fold of whichever row opened
            // the window (recorded by the windowed pile's own accrual key), so an expired window
            // collapses before the scan reads pile contents; with no recorded row the
            // recipe-level fold applies like any other touch.
            settleDoneness(world, claim, donenessFoldFor(claim, recipe, conversions),
                    commandBuffer, null, null);

            long workCycleMs = work.getCycleMs() != null && work.getCycleMs() > 0
                    ? work.getCycleMs() : DEFAULT_CYCLE_MS;
            // What the loads decided (stamped at placement): a pile no loader the gate passes for ever armed is
            // worked attended only, and a spent allowance waits for the next load. Either way the time since forfeits
            // (the station could not have worked it) and the block leaves the index until a load re-registers it.
            List<Custody.ResolvedSocket> sockets = custody.effectiveSockets();
            FactorFormula allowance = unattended.getMaxQuantity();
            boolean limited = allowance != null && !allowance.isEmpty();
            int inputUnitsLeft = Integer.MAX_VALUE;
            if (unattended.hasRequires() && !claim.unattendedArmed()) {
                claim.setUnattendedLastGameTime(nowGame);
                unattendedIndex.evictBlock(blockKey);
                return;
            }
            if (limited) {
                Integer left = claim.unattendedLeft();
                if (left == null) {
                    // A pile no load stamped (loaded before the action asked an allowance): the authored one.
                    left = countOf(allowance, null);
                    claim.setUnattendedLeft(StationCustody.socketIdFor(null, null, sockets), left);
                }
                if (left <= 0) {
                    claim.setUnattendedLastGameTime(nowGame);
                    unattendedIndex.evictBlock(blockKey);
                    return;
                }
                inputUnitsLeft = left;
            }
            // An unattended cycle runs the recipe's authored batch: nobody is there for its factors to read.
            int batch = StationBatch.resolve(recipe != null ? recipe.getBatch() : null, null);
            StationUnattended.Settle settle = StationUnattended.settle(claim,
                    sockets, conversions, recipe != null ? recipe.getYield() : null,
                    custody.effectiveMaxQuantity(), unattended, workCycleMs, nowGame,
                    StationService::liveResourceTypeIdsOf, StationService::liveRawTagsOf,
                    StationMetadataGuard.refusedPieces(claim), batch, inputUnitsLeft);
            if (settle.transformed() && limited) {
                claim.setUnattendedLeft(StationCustody.socketIdFor(null, null, sockets),
                        inputUnitsLeft - settle.consumedUnits());
            }
            if (settle.transformed()) {
                // The settled row's own doneness fold (conversion over recipe) opens/re-stamps
                // the ready window - one batch per settled cycle, exactly what an attended
                // produce phase per cycle would have stamped.
                StationAsset.Conversion row = conversions != null
                        && settle.conversionIndex() >= 0 && settle.conversionIndex() < conversions.length
                        ? conversions[settle.conversionIndex()] : null;
                StationAsset.Doneness fold = row != null
                        ? StationAsset.Doneness.resolve(row.getDoneness(),
                                recipe != null ? recipe.getDoneness() : null)
                        : null;
                if (fold != null && fold.hasReadyWindow() && settle.produceSocketId() != null) {
                    boolean freshWindow = false;
                    for (int i = 0; i < settle.settledCycles(); i++) {
                        freshWindow |= claim.noteDonenessBatch(settle.produceSocketId(), nowGame) == 1;
                    }
                    Custody.States states = custody.getStates();
                    if (freshWindow && states != null && states.getReady() != null
                            && !states.getReady().isBlank() && !blockHeldWorking(blockKey)) {
                        setBlockState(world, claim.blockX, claim.blockY, claim.blockZ, states.getReady());
                    }
                }
                // A single-item socket that gave up its piece loses the prop that rendered it,
                // exactly as an attended consume drops it; the respawn below re-renders whatever
                // the settle left standing there.
                for (StationUnattended.PileDrain drain : settle.drains()) {
                    if (drain.unique() != null) {
                        despawnDisplay(blockKey, drain.socketId(), commandBuffer);
                    }
                }
                respawnDisplayIfMissing(claim, blockKey, commandBuffer);
                healRestingState(world, claim, blockKey);
                // The pile's owner hears that it ran dry, when this settle worked its last input.
                if (conversions != null) {
                    StationAsset.Conversion[] rows = conversions;
                    StationNotices.ranDry(world, claim, id -> StationCustody.matchesAnyConversionInput(rows, id,
                            liveResourceTypeIdsOf(id), liveRawTagsOf(id)), commandBuffer);
                }
            }
            // ONE dirty mark, and only for a TRANSFORM. A clock-only stamp (the first anchor, or
            // a forfeited no-work backlog) stays best-effort in the loaded section instead: it is
            // re-derived safely after an unsaved unload (a fresh anchor owes nothing; a lost
            // forfeit costs at most one MaxCycles-capped burst), while marking it would flag the
            // chunk for a save EVERY pass for every input-starved station on the server.
            if (settle.transformed()) {
                claim.markDirty();
                // The transform is committed to the stash: what it consumed reaches the ONE
                // input-consumed hook now, once, with no worker (nobody is engaged).
                reportUnattendedConsumption(world, claim, settle);
            }
        } catch (Throwable t) {
            Log.warn("STATION unattended settle failed at " + blockKey + ": " + t.getMessage());
        }
    }

    /**
     * An unattended settle's consumption, reported to the ONE input-consumed hook after the
     * transform committed: every socket pile it drained, as the real stacks (the piece's own
     * stack when a single-item socket gave it up) with their sockets, against the claim's block
     * and its committed station and action, with no worker. Never throws.
     */
    private static void reportUnattendedConsumption(@Nonnull World world, @Nonnull StationCustodyClaim claim,
            @Nonnull StationUnattended.Settle settle) {
        try {
            UUID worldUuid = worldUuidOf(world);
            if (worldUuid == null || settle.drains().isEmpty()) {
                return;
            }
            List<ConsumedInput> consumed = new ArrayList<>();
            for (StationUnattended.PileDrain drain : settle.drains()) {
                consumed.addAll(ConsumedInput.fromPile(drain.socketId(), drain.drained(), drain.unique()));
            }
            onInputConsumed(world.getEntityStore().getStore(), InputConsumption.unattended(worldUuid,
                    claim.blockX, claim.blockY, claim.blockZ, claim.stationId, claim.actionId, List.copyOf(consumed)));
        } catch (Throwable t) {
            Log.fine("STATION unattended input report skipped for '" + claim.stationId + "': " + t.getMessage());
        }
    }

    /**
     * The doneness fold an unattended touch settles against: the CONVERSION-level resolve of the
     * row whose accrual key the windowed pile carries (the row that opened the window), falling
     * back to the recipe-level fold when no row is recorded or it no longer resolves - the same
     * fold every generic touch point uses.
     */
    @Nullable
    private static StationAsset.Doneness donenessFoldFor(@Nonnull StationCustodyClaim claim,
            @Nullable StationAsset.Recipe recipe, @Nullable StationAsset.Conversion[] conversions) {
        StationAsset.Doneness recipeLevel = recipe != null ? recipe.getDoneness() : null;
        String windowedSocket = claim.donenessWindowSocketId();
        if (windowedSocket != null && conversions != null) {
            for (String key : claim.pendingCycles(windowedSocket).keySet()) {
                int index = StationUnattended.parseAccrualIndex(key);
                if (index >= 0 && index < conversions.length && conversions[index] != null) {
                    return StationAsset.Doneness.resolve(conversions[index].getDoneness(), recipeLevel);
                }
            }
        }
        return StationAsset.Doneness.resolve(null, recipeLevel);
    }

    /** Indexes {@code blockKey} when {@code action} authors an enabled {@code Work.Unattended} over a Custody group. */
    private void registerUnattendedIfEnabled(@Nonnull String blockKey,
            @Nonnull ActionResolver.ResolvedAction action) {
        StationAsset.Work work = action.getWork();
        StationAsset.Work.Unattended unattended = work != null ? work.getUnattended() : null;
        if (unattended != null && unattended.effectiveEnabled() && action.getCustody() != null) {
            unattendedIndex.register(blockKey);
        }
    }

    /** {@link #registerUnattendedIfEnabled} resolved from a claim's own committed station/action. */
    private void registerUnattendedIfCapable(@Nonnull String blockKey, @Nonnull StationCustodyClaim claim) {
        StationAsset asset = StationCatalog.getInstance().getStation(claim.stationId);
        if (asset != null) {
            registerUnattendedIfEnabled(blockKey, ActionResolver.resolve(asset, claim.actionId));
        }
    }

    /**
     * Decision 90's payout half: pays the GATHERING player everything the given piles' accrued
     * unattended cycles are owed, then fires {@code StationUnattendedGatheredEvent}. Called at
     * every present-player path that takes a pile out of the world (press-F retrieval, the stop
     * hand-back, the anchor sweep) BEFORE the pile is removed; the pile's owner does NOT gate the
     * grant - the Share rules already gated who can gather, and the gatherer earns it.
     *
     * <ul>
     *   <li><b>Contributions</b>: the action's {@code Work.PerCycleContributions}
     *       (extension-merged), each at the IDLE rate ({@code Work.Idle.Fraction}'s reader
     *       default when unauthored - the same fraction an idle cycle pays) times the
     *       {@code ContributionScale} ladder resolved against the GATHERER, times the granted
     *       cycles - forwarded on the event, never interpreted here.</li>
     *   <li><b>Rolls</b>: the action's effective {@code Bonus}, replayed ONE PASS PER GRANTED
     *       CYCLE against one gatherer snapshot - "as if attended", per-cycle chance independence
     *       and per-cycle pool draws included (the ceiling - the SMALLER of the action's
     *       {@code Work.Unattended.MaxCycles} and the owner's Settings
     *       {@code Limits.MaxUnattendedGatherCycles} when authored - keeps this at most
     *       that many passes, so no batched Repeat approximation is needed). Items,
     *       droplists, commands and effects land on the gatherer; earned cues play sessionless at
     *       the block; {@code OutputItems} pays extra units of the accrued conversion's own
     *       primary output.</li>
     *   <li><b>The documented boundary</b>: a replayed roll's one-shot
     *       {@code rpgstations:contribution} grants do NOT fire - they are completion-shaped
     *       posts with no cycle event to ride at a gather, exactly the case
     *       {@code StationRewardKinds.Sink#acceptsCycleGrants} exists for. Only per-cycle
     *       contributions and per-cycle rolls accrue.</li>
     * </ul>
     */
    private void grantAccruedAtGather(@Nonnull World world, @Nonnull StationCustodyClaim claim,
            @Nonnull List<String> socketIds, @Nullable Store<EntityStore> store,
            @Nullable Ref<EntityStore> ref, @Nullable PlayerRef playerRef,
            @Nullable CommandBuffer<EntityStore> commandBuffer) {
        try {
            if (store == null || ref == null || !ref.isValid() || playerRef == null
                    || !claim.carriesAccruedCycles(socketIds)) {
                return;
            }
            UUID gathererId = playerRef.getUuid();
            UUID worldUuid = playerRef.getWorldUuid();
            Player player = store.getComponent(ref, Player.getComponentType());
            StationAsset asset = StationCatalog.getInstance().getStation(claim.stationId);
            if (gathererId == null || worldUuid == null || player == null || asset == null) {
                return;
            }
            ActionResolver.ResolvedAction action = ActionResolver.resolve(asset, claim.actionId);
            StationAsset.Work work = action.getWork();
            StationAsset.Work.Unattended unattended = work != null ? work.getUnattended() : null;
            int maxCycles = unattended != null ? unattended.effectiveMaxCycles()
                    : StationAsset.Work.Unattended.DEFAULT_MAX_CYCLES;
            // The gather end of the ceiling can be the GATHERER's own (Work.Unattended.GatherMaxCycles), read
            // before the plan so the plan pays what they are owed; never below one cycle.
            FactorFormula gatherCeiling = unattended != null ? unattended.getGatherMaxCycles() : null;
            if (gatherCeiling != null && !gatherCeiling.isEmpty()) {
                FactorLookup gatherer = FactorRegistryImpl.getInstance().snapshotFor(
                        buildGatherFactorContext(store, playerRef, gathererId, claim.stationId,
                                ActionResolver.actionTargetId(asset, action.getActionId()), action, player, 0,
                                gatheredPiece(claim, socketIds)));
                maxCycles = Math.max(1, countOf(gatherCeiling, gatherer));
            }
            // The owner ceiling (Settings Limits.MaxUnattendedGatherCycles): min of caps with the
            // action's own knob, read live like every other limit so a reload applies at once.
            RpgStationsSettingsAsset.Limits ownerLimits = limits();
            if (ownerLimits != null) {
                maxCycles = ownerLimits.clampGatherCycles(maxCycles);
            }
            Map<String, Integer> accrued = claim.drainAccruedCycles(socketIds);
            if (accrued.isEmpty()) {
                return;
            }
            claim.markDirty();
            StationUnattended.GatherPlan plan = StationUnattended.gatherPlan(accrued, maxCycles);
            if (!plan.anythingOwed()) {
                return;
            }

            // ONE gatherer snapshot for the whole batch - every factor (tool, stat, whatever a
            // consumer registered) resolves against the GATHERING player, decision 90's rule.
            String actionTarget = ActionResolver.actionTargetId(asset, action.getActionId());
            FactorLookup snapshot = FactorRegistryImpl.getInstance().snapshotFor(
                    buildGatherFactorContext(store, playerRef, gathererId, claim.stationId, actionTarget,
                            action, player, plan.grantCycles(), gatheredPiece(claim, socketIds)));

            Contribution[] merged = work != null ? work.getPerCycleContributions() : null;
            if (actionTarget != null) {
                merged = ExtensionCatalog.getInstance()
                        .applyToActionContributions(claim.stationId, actionTarget, merged);
            }
            double idleFraction = StationToolScaling.resolvedIdleFraction(
                    work != null && work.getIdle() != null ? work.getIdle().getFraction() : null);
            double scale = ContributionScaling.multiplier(action.getContributionScale(), snapshot::resolve);
            List<StationContribution> contributions = StationUnattended.scaledByCycles(
                    contributionsFrom(merged, true, idleFraction, scale), plan.grantCycles());

            LootEngine.Resolved resolvedBonus = StationLootEngine.resolve(effectiveBonus(asset, action));
            if (!resolvedBonus.rolls().isEmpty() || !resolvedBonus.pools().isEmpty()) {
                int cycleIndex = 0;
                for (Map.Entry<Integer, Integer> alloc : plan.cyclesByConversionIndex().entrySet()) {
                    String outputItemId = accruedPrimaryOutputId(asset, action, alloc.getKey());
                    for (int i = 0; i < alloc.getValue(); i++) {
                        StationLootEngine.GrantResult result = StationLootEngine.rollAndGrant(resolvedBonus,
                                StationLootEngine.TRIGGER_CYCLE, snapshot, player, playerRef,
                                claim.stationId, action.getActionId(), ++cycleIndex, commandBuffer, store,
                                claim.blockX, claim.blockY, claim.blockZ);
                        applyGatherGrantResult(world, claim, store, ref, playerRef, commandBuffer,
                                player, result, outputItemId);
                    }
                }
            }

            StationEvents.fireUnattendedGathered(store, playerRef, gathererId, ref, worldUuid,
                    claim.blockX, claim.blockY, claim.blockZ,
                    claim.stationId, action.getActionId(), plan.grantCycles(), contributions);
        } catch (Throwable t) {
            Log.warn("STATION unattended gather grant failed: " + t.getMessage(), t);
        }
    }

    /**
     * The sessionless twin of {@link #applyGrantResult}, for a gather's replayed roll pass: item
     * notifications fire directly (there is no session ledger to fold into), earned cues play
     * through the sessionless block playback against the claim's own action moments, effects
     * apply on the gatherer and live out their own duration (completion-shaped - no session
     * exists to track and strip them), and {@code OutputItems} resolves once per pass and pays
     * extra units of the accrued conversion's primary output. A replayed roll's one-shot
     * contribution grants are deliberately dropped (see {@link #grantAccruedAtGather}).
     *
     * <p>Fires NO {@code StationOutputProducedEvent}, unlike its attended twin: unattended output
     * surfaces exactly once, on the {@code StationUnattendedGatheredEvent} the gather fires after
     * this pass, so a listener counting a worker's output never sees a gathered batch twice.
     */
    private void applyGatherGrantResult(@Nonnull World world, @Nonnull StationCustodyClaim claim,
            @Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef playerRef,
            @Nullable CommandBuffer<EntityStore> commandBuffer, @Nonnull Player player,
            @Nonnull StationLootEngine.GrantResult result, @Nullable String outputItemId) {
        if (!result.anyGranted()) {
            return;
        }
        int resolved = OutputItemResolver.resolve(result.getOutputItems(),
                () -> ThreadLocalRandom.current().nextDouble());
        if (resolved > 0 && outputItemId != null) {
            boolean landed = ItemGrantUtil.grantOrDrop(player, new ItemStack(outputItemId, resolved),
                    commandBuffer, store, claim.blockX, claim.blockY, claim.blockZ);
            if (landed) {
                notifyItemGain(playerRef, outputItemId, resolved);
            }
        }
        // The same origin split the attended twin makes: an Expected roll's items are ordinary
        // output, a find's are the gold row.
        for (Map.Entry<String, Integer> e : result.getExpectedItems().entrySet()) {
            notifyItemGain(playerRef, e.getKey(), e.getValue());
        }
        for (Map.Entry<String, Integer> e : result.getFoundItems().entrySet()) {
            notifyLuckyFind(playerRef, e.getKey(), e.getValue());
        }
        StationFinds.record(store, ref, result);
        for (String cue : result.getCues()) {
            playPresentationAt(world, playerRef, ref, claimActionMoment(claim, cue),
                    claim.blockX, claim.blockY, claim.blockZ);
        }
        for (EffectRef effect : result.getEffectGrants()) {
            if (effect == null || !effect.hasId()) {
                continue;
            }
            try {
                Long durMs = effect.getDurationMs();
                if (durMs != null && durMs > 0) {
                    NativeEffectUtil.applyFor(store, ref, effect.getId(), durMs / 1000f,
                            OverlapBehavior.OVERWRITE);
                } else {
                    NativeEffectUtil.apply(store, ref, effect.getId());
                }
            } catch (Throwable t) {
                Log.fine("STATION gather effect grant failed: " + t.getMessage());
            }
        }
    }

    /**
     * A per-player count formula's reading ({@code Work.Unattended.MaxQuantity}, {@code GatherMaxCycles}): Base plus
     * its weighted Factors through {@code lookup}, held in its Clamp and rounded, never below 0. A null
     * {@code lookup} (nobody to ask) reads the authored Base, every term contributing nothing.
     */
    static int countOf(@Nonnull FactorFormula formula, @Nullable FactorLookup lookup) {
        double value = lookup == null ? formula.evaluate((factorId, param) -> null) : formula.evaluate(lookup::resolve);
        return Double.isFinite(value) ? (int) Math.max(0L, Math.min(Integer.MAX_VALUE, Math.round(value))) : 0;
    }

    /**
     * A pre-session factor lookup for the player pressing at a station (the loader at placement, the placer a
     * preview speaks to): no session, so session seconds and the cycle index read 0, {@code piece} the custody
     * piece the press is about. Carries the press's store, so a reading that needs the player's live entity (a
     * stat, a track pick) answers as it does in a session.
     */
    @Nonnull
    private static FactorLookup pressLookup(@Nonnull Store<EntityStore> store, @Nonnull PlayerRef playerRef,
            @Nonnull StationAsset asset, @Nonnull ActionResolver.ResolvedAction action, @Nullable ItemStack piece) {
        FactorContext ctx = FactorContext.builder()
                .store(store)
                .playerRef(playerRef)
                .playerId(playerRef.getUuid())
                .stationId(asset.getId())
                .actionId(action.getActionId())
                .sessionSeconds(0L)
                .cycleIndex(0)
                .contributions(contributionParams(asset.getId(),
                        ActionResolver.actionTargetId(asset, action.getActionId()), action.getWork()))
                .item(piece)
                .build();
        return FactorRegistryImpl.getInstance().snapshotFor(ctx);
    }

    /**
     * Stamps a just-placed load for unattended work ({@code Work.Unattended.Requires} and {@code MaxQuantity}), read
     * of the LOADER: a loader the gate passes for arms the pile and sets its allowance afresh; a loader it refuses
     * leaves whatever stamp stands, so a sharer topping a pile up never stops it. True when this load armed the
     * pile, which is when the loader is told the station keeps working without them. An action that asks neither
     * stamps nothing (every pile of it works unattended, as before the two leaves existed). Never throws.
     */
    private boolean stampUnattendedLoad(@Nonnull World world, int blockX, int blockY, int blockZ,
            @Nonnull Store<EntityStore> store, @Nonnull PlayerRef playerRef, @Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, @Nullable Custody.ResolvedSocket socket) {
        try {
            StationAsset.Work work = action.getWork();
            StationAsset.Work.Unattended unattended = work != null ? work.getUnattended() : null;
            if (unattended == null || !unattended.effectiveEnabled() || action.getCustody() == null) {
                return false;
            }
            FactorFormula allowance = unattended.getMaxQuantity();
            boolean limited = allowance != null && !allowance.isEmpty();
            if (!unattended.hasRequires() && !limited) {
                return false;
            }
            StationCustodyClaim claim = custodyClaimAt(world, blockX, blockY, blockZ);
            if (claim == null) {
                return false;
            }
            FactorLookup loader = pressLookup(store, playerRef, asset, action, null);
            if (unattended.hasRequires() && !StationGates.passes(unattended.getRequires(), loader)) {
                return false;
            }
            String socketId = socket != null ? socket.id()
                    : StationCustody.socketIdFor(null, null, action.getCustody().effectiveSockets());
            claim.stampUnattendedLoad(socketId, limited ? countOf(allowance, loader) : null);
            claim.markDirty();
            return true;
        } catch (Throwable t) {
            Log.fine("STATION unattended load stamp skipped at '" + asset.getId() + "': " + t.getMessage());
            return false;
        }
    }

    /** The accrued conversion's primary-output item id ({@code null} when the index no longer resolves one). */
    @Nullable
    private static String accruedPrimaryOutputId(@Nonnull StationAsset asset,
            @Nonnull ActionResolver.ResolvedAction action, @Nullable Integer conversionIndex) {
        if (conversionIndex == null || conversionIndex < 0) {
            return null;
        }
        StationAsset.Conversion[] all = allConversionsFor(asset, action);
        if (conversionIndex >= all.length || all[conversionIndex] == null) {
            return null;
        }
        Ingredient primary = all[conversionIndex].primaryOutput();
        return primary != null ? primary.getItemId() : null;
    }

    /**
     * {@code buildFactorContext}'s gatherer twin: no session, so session seconds read 0 and the
     * cycle index is the granted batch size; {@code item} is the piece the gathered work was about
     * (the gathered pile's unique stack, else a bare stack of what it settled).
     */
    @Nonnull
    static FactorContext buildGatherFactorContext(@Nonnull Store<EntityStore> store,
            @Nonnull PlayerRef playerRef, @Nonnull UUID playerId, @Nonnull String stationId,
            @Nullable String actionTarget, @Nonnull ActionResolver.ResolvedAction action,
            @Nonnull Player player, int cycleIndex, @Nullable ItemStack item) {
        return FactorContext.builder()
                .store(store)
                .playerRef(playerRef)
                .playerId(playerId)
                .stationId(stationId)
                .actionId(action.getActionId())
                .sessionSeconds(0L)
                .cycleIndex(cycleIndex)
                .toolPower(resolveHeldToolPower(player, action.getTool()))
                .toolDurabilityPercent(resolveHeldToolDurabilityPercent(player))
                .toolPowers(resolveHeldToolPowers(player))
                .toolQuality(resolveHeldToolQuality(player))
                .toolItemLevel(resolveHeldToolItemLevel(player))
                .contributions(contributionParams(stationId, actionTarget, action.getWork()))
                .item(item)
                .build();
    }

    /**
     * The piece a GATHER is about, for the sessionless factor context: the first gathered pile's
     * unique stack, else a bare stack of the oldest item standing in it, else null.
     */
    @Nullable
    private static ItemStack gatheredPiece(@Nonnull StationCustodyClaim claim, @Nonnull List<String> socketIds) {
        for (String socketId : socketIds) {
            ItemStack unique = claim.uniqueStack(socketId);
            if (unique != null) {
                return unique;
            }
            String oldest = oldestPlacedItemId(claim, socketId);
            if (oldest != null) {
                return bareStack(oldest);
            }
        }
        return null;
    }

    /**
     * Immediate, sessionless presentation playback at a block - the structure-moment route
     * ({@code StationStructures} delegates its pattern moments here): sounds, facing-relative
     * particles and (when a player is known) the shake play at the block center NOW
     * ({@code DelayMs} is not honored on this route; a session's cue queue is where delays live),
     * and the interaction/effect payloads fire on {@code ref} when one is supplied. Never throws.
     */
    static void playPresentationAt(@Nonnull World world, @Nullable PlayerRef playerRef,
            @Nullable Ref<EntityStore> ref, @Nullable Presentation p, int x, int y, int z) {
        if (p == null) {
            return;
        }
        try {
            Store<EntityStore> store = world.getEntityStore().getStore();
            Vector3d pos = new Vector3d(x + 0.5, y + 0.5, z + 0.5);
            Presentation.SoundCue[] sounds = p.getSounds();
            if (sounds != null) {
                for (Presentation.SoundCue cue : sounds) {
                    if (cue != null && cue.hasEventId()) {
                        Sound3D.play(cue.getEventId(), pos, store, "STATION");
                    }
                }
            }
            spawnPresentationParticles(store, p.getParticles(), pos, () -> blockYawSafe(world, x, y, z));
            Presentation.Shake shake = p.getShake();
            if (shake != null && playerRef != null && shake.getEffectId() != null
                    && !shake.getEffectId().isBlank()) {
                float intensity = shake.getIntensity() != null ? shake.getIntensity().floatValue() : 1.0f;
                CameraShakeService.shake(playerRef, shake.getEffectId(), intensity);
            }
            if (ref != null && ref.isValid()) {
                Presentation.Interaction interaction = p.getInteraction();
                if (interaction != null && interaction.hasId()) {
                    NativeChainFire.fire(store, ref, interaction.getId(), InteractionType.Use);
                }
                EffectRef effect = p.getEffect();
                if (effect != null && effect.hasId()) {
                    Long durMs = effect.getDurationMs();
                    if (durMs != null && durMs > 0) {
                        NativeEffectUtil.applyFor(store, ref, effect.getId(), durMs / 1000f,
                                OverlapBehavior.OVERWRITE);
                    } else {
                        NativeEffectUtil.apply(store, ref, effect.getId());
                    }
                }
            }
        } catch (Throwable t) {
            Log.fine("STATION sessionless moment playback failed at (" + x + ", " + y + ", " + z + "): "
                    + t.getMessage());
        }
    }

    /** The block's facing yaw for a sessionless moment's facing-relative particle offset; 0.0 fail-soft. */
    private static double blockYawSafe(@Nonnull World world, int x, int y, int z) {
        try {
            return StationBlockFacing.yawRadians(world, x, y, z);
        } catch (Throwable t) {
            return 0.0;
        }
    }

    /**
     * Live {@code ItemResourceType} family ids for {@code itemId} ({@code []} when unresolvable): the ones its own
     * asset names, then the ones a resource alias file adds ({@link ResourceAliasCatalog}). The ONE funnel every
     * custody acceptance, selection and drain reads an item's families through (the bag route's own resource check
     * does not), so an aliased item is taken and consumed as a
     * member of the family it counts as, once.
     */
    @Nonnull
    static String[] liveResourceTypeIdsOf(@Nullable String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return new String[0];
        }
        Item item = Item.getAssetMap().getAsset(itemId);
        if (item == null) {
            return new String[0];
        }
        ItemResourceType[] types = item.getResourceTypes();
        int own = types == null ? 0 : types.length;
        List<String> extra = ResourceAliasCatalog.getInstance().extraTypesOf(itemId);
        if (own == 0 && extra.isEmpty()) {
            return new String[0];
        }
        String[] out = new String[own + extra.size()];
        for (int i = 0; i < own; i++) {
            out[i] = types[i] != null ? types[i].id : null;
        }
        for (int i = 0; i < extra.size(); i++) {
            out[own + i] = extra.get(i);
        }
        return out;
    }

    /** Live raw tags for {@code itemId} (the SAME route every tag matcher reads), empty when unresolvable. */
    @Nonnull
    static Map<String, String[]> liveRawTagsOf(@Nullable String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return Map.of();
        }
        Item item = Item.getAssetMap().getAsset(itemId);
        if (item == null) {
            return Map.of();
        }
        AssetExtraInfo.Data data = item.getData();
        if (data == null) {
            return Map.of();
        }
        Map<String, String[]> raw = data.getRawTags();
        return raw != null ? raw : Map.of();
    }

    /**
     * The action-selection choke point: walks {@code asset}'s ORDERED {@code Actions} list and
     * returns the first action whose {@code Select} is absent or matches the player's CURRENTLY HELD
     * active-hotbar stack (item id, EVERY resolved resource-type family, native raw tags, the
     * functional route - {@link #liveFunctionOf} - and the stack's quality - {@link #liveQualityOf})
     * AND whose own {@code Requires} gate passes -
     * {@code Requires} is a "when it applies" concern beside {@code Select}, so a matching action
     * whose gate is shut yields to the next matching one (the cooking pit's Grill yields to Stew
     * while the pot covers the flame). When EVERY matching action's gate is shut, the FIRST match
     * is returned anyway so the engage gate below denies it with the honest requirements-unmet
     * toast - a single-action station therefore selects and denies byte-identically to the
     * pre-gate walk. {@code null} when nothing matches, or when the station authors no actions.
     */
    @Nullable
    private static String selectActionForHeld(@Nonnull StationAsset asset, @Nonnull Player player,
            @Nonnull PlayerRef playerRef, @Nonnull Map<String, Boolean> socketsFilled,
            @Nullable StationCustodyClaim claim) {
        ItemStack held = PlayerAccess.activeHotbarItem(player);
        String heldItemId = held != null ? held.getItemId() : null;
        List<String> candidates = ActionResolver.selectActionsByFamily(asset, heldItemId,
                liveResourceTypeIdsOf(heldItemId), liveRawTagsOf(heldItemId), liveFunctionOf(heldItemId),
                liveQualityOf(held));
        return firstAdmitted(asset, candidates, playerRef, socketsFilled, claim);
    }

    /**
     * The gate-aware pick over {@code candidates} (matching actions, in authored order): the first
     * whose own {@code Requires} lets {@code playerRef} in, else the FIRST candidate, so the engage
     * gate denies it with the honest requirements-unmet toast; {@code null} for no candidates. The
     * one rule the held-item walk ({@link #selectActionForHeld}) and the block-state recovery share,
     * so a gated variant ahead of its base action yields to it on both paths.
     */
    @Nullable
    private static String firstAdmitted(@Nonnull StationAsset asset, @Nonnull List<String> candidates,
            @Nonnull PlayerRef playerRef, @Nonnull Map<String, Boolean> socketsFilled,
            @Nullable StationCustodyClaim claim) {
        for (String actionId : candidates) {
            ActionResolver.ResolvedAction candidate = ActionResolver.resolve(asset, actionId);
            if (requiresRefusal(candidate.getRequires(), playerRef, asset, candidate, socketsFilled,
                    gatePiece(claim, candidate)) == null) {
                return actionId;
            }
        }
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    /**
     * The piece a {@code Requires} gate is about, at a press: the SAME capture a program pass makes
     * for the item factors ({@link #pieceInCustody}: the first Item socket's unique stack, else a
     * bare stack of its oldest material) read off the block's standing claim, so a gate over
     * {@code hytale:item_*} judges the piece already placed. Null when the action authors no
     * custody or nothing stands in it: the inventory route's piece is the chosen conversion's
     * input, and no conversion is chosen before a session exists, so that route's gate reads no
     * item (the item factors answer null there, and a condition over them fails closed).
     */
    @Nullable
    static ItemStack gatePiece(@Nullable StationCustodyClaim claim,
            @Nonnull ActionResolver.ResolvedAction action) {
        Custody custody = action.getCustody();
        if (custody == null || claim == null) {
            return null;
        }
        return pieceInCustody(claim, custody.effectiveSockets(), null, null);
    }

    /**
     * The {@code rpgstations:socket_filled} readings for one block, keyed by socket id: the UNION
     * over EVERY action's effective sockets (a Block socket is world state at the block, so a
     * sibling action may gate on it; the first action's reading wins a duplicate id), each
     * answered by {@link #socketsFilledInto}'s rule - an Item socket by its pile, a Block socket
     * by its world block. Computed once per press and shared by selection and the engage gate.
     */
    @Nonnull
    private static Map<String, Boolean> socketsFilledAt(@Nullable World world, int blockX, int blockY,
            int blockZ, @Nonnull StationAsset asset, @Nullable StationCustodyClaim claim) {
        Map<String, Boolean> out = new LinkedHashMap<>();
        try {
            for (String actionId : ActionResolver.actionIds(asset)) {
                Custody custody = ActionResolver.resolve(asset, actionId).getCustody();
                if (custody == null) {
                    continue;
                }
                socketsFilledInto(out, custody.effectiveSockets(), claim,
                        socket -> blockSocketSatisfied(world, blockX, blockY, blockZ, socket));
            }
        } catch (Throwable t) {
            Log.fine("STATION socket-filled readings failed at (" + blockX + ", " + blockY + ", "
                    + blockZ + "): " + t.getMessage());
        }
        return out;
    }

    /**
     * PURE core of {@link #socketsFilledAt}: folds one resolved socket list into {@code out}
     * (existing ids keep their reading - first writer wins), answering each socket by the
     * {@code socket_filled} rule: an Item socket is filled while its pile holds anything, a Block
     * socket while {@code blockSatisfied} says its world block stands and matches.
     */
    static void socketsFilledInto(@Nonnull Map<String, Boolean> out,
            @Nonnull List<Custody.ResolvedSocket> sockets, @Nullable StationCustodyClaim claim,
            @Nonnull Predicate<Custody.ResolvedSocket> blockSatisfied) {
        for (Custody.ResolvedSocket socket : sockets) {
            if (out.containsKey(socket.id())) {
                continue;
            }
            boolean filled = socket.itemRoute()
                    ? claim != null && !claim.isEmpty(socket.id())
                    : blockSatisfied.test(socket);
            out.put(socket.id(), filled);
        }
    }

    /**
     * The held item's FUNCTIONAL route (design 9.1's {@code ActionInput.Function}, phase 2 leg E -
     * previously schema-only, resolved for the first time here): {@code "Weapon"}/{@code "Armor"}/
     * {@code "Tool"} tested against the live {@link Item} shape - the item's own weapon/armor/tool
     * group is the whole test, no registry involved. {@code null} when unresolvable or none apply.
     */
    @Nullable
    private static String liveFunctionOf(@Nullable String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return null;
        }
        Item item = Item.getAssetMap().getAsset(itemId);
        if (item == null) {
            return null;
        }
        ItemWeapon weapon = item.getWeapon();
        if (weapon != null) {
            return "Weapon";
        }
        ItemArmor armor = item.getArmor();
        if (armor != null) {
            return "Armor";
        }
        return item.getTool() != null ? "Tool" : null;
    }

    /**
     * The held or placed STACK's quality, the native {@code ItemQuality} id its quality index
     * resolves to ({@link ItemStack#getQualityIndex}: the quality given to that stack, else its
     * item's current quality), which an {@code ActionInput.Quality} route reads,
     * through the library's one item reader ({@link ItemReadings#qualityId(ItemStack)}). Null for no
     * stack, or an index that resolves to no quality.
     */
    @Nullable
    static String liveQualityOf(@Nullable ItemStack stack) {
        return ItemReadings.qualityId(stack);
    }

    /**
     * Whether a piece is no gear, or one the protect-list files in scope at {@code stationId}'s action
     * {@code actionId} refuse: the same two words a station's placement routing asks, for a caller that takes a piece
     * without a station (the field salvage page). Gear is an item with a weapon, armor or tool group, or the
     * {@code Utility} type tag.
     */
    public static boolean refusedAsGear(@Nonnull String stationId, @Nonnull String actionId,
            @Nullable ItemStack stack) {
        if (ItemStack.isEmpty(stack)) {
            return true;
        }
        String itemId = stack.getItemId();
        String function = liveFunctionOf(itemId);
        Map<String, String[]> tags = liveRawTagsOf(itemId);
        String[] types = tags.get("Type");
        boolean utility = types != null && Arrays.stream(types).anyMatch("Utility"::equalsIgnoreCase);
        if (function == null && !utility) {
            return true;
        }
        return ProtectListCatalog.getInstance().protects(stationId, actionId, itemId, liveResourceTypeIdsOf(itemId),
                tags, function, liveQualityOf(stack));
    }

    /**
     * An item's own quality id, for a material with no stack behind it (a counted pile entry,
     * which a pile keeps as an id and a count), read by {@link ItemReadings#qualityId(Item)}. Null
     * when unresolvable.
     */
    @Nullable
    private static String liveQualityOf(@Nullable String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return null;
        }
        try {
            return ItemReadings.qualityId(Item.getAssetMap().getAsset(itemId));
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * The quality a pile entry carries: the socket's real stack's own when the entry IS that piece
     * ({@code unique} of the same item), else the entry item's.
     */
    @Nullable
    private static String pileEntryQualityOf(@Nullable ItemStack unique, @Nullable String itemId) {
        if (unique != null && itemId != null && itemId.equalsIgnoreCase(unique.getItemId())) {
            return liveQualityOf(unique);
        }
        return liveQualityOf(itemId);
    }

    // ==================== Requires gate (design section 4.4.2) ====================

    /**
     * Asks {@code reqs} (the shared {@code Requires} block) of {@code playerRef}: null when it passes or asks
     * nothing, else the one line that says what is missing, worded by the shared refusal mapping. Asked through
     * {@link FactorRegistryImpl#refusal} against a fresh pre-session {@link FactorContext} (a degenerate one,
     * since no session exists yet: {@code sessionSeconds}/{@code cycleIndex} 0), so this mod's session readings
     * answer here and every other condition (a permission, a quest, another mod's factor, an {@code AnyOf}) is
     * the server's one evaluator's. A player with no id is refused with the gate's generic line.
     *
     * <p>Called at engage with the station's own entry gate and the selected action's (the two are
     * ANDed and neither defaults the other), and per CANDIDATE inside the gate-aware
     * {@link #selectActionForHeld} walk. {@code action} anchors the context either way: the
     * running action owns the contribution channels a condition may read, extension-appended
     * entries included. {@code socketsFilled} is the press's one socket-satisfaction snapshot
     * ({@link #socketsFilledAt}), backing {@code rpgstations:socket_filled}; {@code piece} is the
     * custody piece the press is about ({@link #gatePiece}), backing the {@code hytale:item_*}
     * factors, null on the inventory route.
     */
    @Nullable
    private static Message requiresRefusal(@Nullable GateSpec reqs, @Nonnull PlayerRef playerRef,
            @Nonnull StationAsset asset, @Nonnull ActionResolver.ResolvedAction action,
            @Nonnull Map<String, Boolean> socketsFilled, @Nullable ItemStack piece) {
        if (reqs == null || reqs.isEmpty()) {
            return null;
        }
        UUID playerId = playerRef.getUuid();
        if (playerId == null) {
            return RefusalLines.line((String) null);
        }
        FactorContext ctx = FactorContext.builder()
                .playerRef(playerRef)
                .playerId(playerId)
                .stationId(asset.getId())
                .actionId(action.getActionId())
                .sessionSeconds(0L)
                .cycleIndex(0)
                .contributions(contributionParams(asset.getId(),
                        ActionResolver.actionTargetId(asset, action.getActionId()), action.getWork()))
                .socketsFilled(socketsFilled)
                .item(piece)
                .build();
        return FactorRegistryImpl.getInstance().refusal(reqs, ctx);
    }

    // ==================== Helpers ====================

    /**
     * The registered block-TYPE id at (x,y,z) (state-variant DISTINCT - a flip to {@code Loaded}
     * reads back as a different id), or {@code null} when unreadable (chunk unloaded). Read
     * through ziggfreed-common's {@code BlockOps}, the library's one raw-block-IO seam; air reads
     * as the engine's own {@code "Empty"} key, which is an answer, not a failure. The block-gone
     * check's FALLBACK comparand for a block with no containing Item.
     */
    @Nullable
    private static String blockTypeIdAt(@Nonnull World world, int x, int y, int z) {
        return BlockOps.blockItemIdAt(world.getChunkStore(), x, y, z);
    }

    /**
     * The station's own ITEM id for the block at (x,y,z) - the fallback summary-crest icon when a
     * station authors no {@code Identity.Icon}, and the block-gone check's PRIMARY comparand.
     * Captured at ENGAGE only.
     *
     * <p>Resolves through the block's containing Item asset ({@code BlockOps.itemOf}), NOT the raw
     * block-type id: a custody-governed station only engages after its materials are placed, which
     * has already flipped the block to a state variant, and a state variant is a DISTINCT
     * generated-key {@code BlockType} whose own id (e.g. {@code "*RPG_Station_Sawmill_Loaded"}) is
     * not a real item id. Every state variant of one block shares the SAME containing Item, so this
     * read is stable across the engine's own flips. Falls back to the raw block-type id only for a
     * block with no containing Item at all; air answers {@code null}.
     */
    @Nullable
    private static String blockItemIdAt(@Nonnull World world, int x, int y, int z) {
        try {
            String blockTypeId = BlockOps.blockItemIdAt(world.getChunkStore(), x, y, z);
            if (blockTypeId == null) {
                return null;
            }
            Item item = BlockOps.itemOf(blockTypeId);
            String id = item != null ? item.getId() : blockTypeId;
            return id != null && !id.isBlank() && !"Empty".equals(id) ? id : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * The block's CURRENTLY PERSISTED interaction-state name at (x,y,z) (e.g. custody's own
     * {@code "BarsPlaced"}/{@code "WeaponPlaced"}), or {@code null} when unreadable or the block
     * authors no state family at all. The live block id already names the CURRENT state variant,
     * and {@link BlockType#getCurrentInteractionState} is the reverse lookup from that variant
     * back to its state NAME - the exact inverse of {@code BlockType#getBlockForState}
     * (name to variant), which {@link #setBlockState} uses to WRITE a state.
     */
    @Nullable
    private static String currentBlockStateName(@Nonnull World world, int x, int y, int z) {
        try {
            String blockTypeId = BlockOps.blockItemIdAt(world.getChunkStore(), x, y, z);
            BlockType bt = blockTypeId != null ? BlockType.getAssetMap().getAsset(blockTypeId) : null;
            return bt != null ? bt.getCurrentInteractionState() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Localized station display name: explicit NameKey (already a full id), else the rpgstations.station.<id>.name convention. */
    @Nonnull
    private static Message stationNameMsg(@Nonnull StationAsset asset) {
        String key = asset.getIdentity() != null && asset.getIdentity().getNameKey() != null
                ? asset.getIdentity().getNameKey()
                : "rpgstations.station." + asset.getId() + ".name";
        return Msg.key(key);
    }

    /**
     * The display-name {@link Message} for a station id referenced only by id (an anchor's target
     * station, scope-2 wave 3): the resolved asset's own {@code Identity.NameKey} when the station
     * is loaded, else the {@code rpgstations.station.<id>.name} convention key - so an anchor-deny
     * toast names the OTHER station the same way {@link #stationNameMsg} names the primary one.
     */
    @Nonnull
    private static Message anchorStationNameMsg(@Nullable String stationId) {
        if (stationId == null || stationId.isBlank()) {
            return Msg.raw("");
        }
        StationAsset asset = StationCatalog.getInstance().getStation(stationId);
        if (asset != null) {
            return stationNameMsg(asset);
        }
        return Msg.key("rpgstations.station." + stationId.toLowerCase(java.util.Locale.ROOT) + ".name");
    }

    /**
     * Native item/block display name as a client-resolved {@link Message}: the native {@code
     * server.items.<id>.name} key (vanilla/base-game items - most consumed/produced ledger rows,
     * e.g. the sawmill's logs/planks or the anvil's bars) FIRST, then the {@code items.<id>.name}
     * namespace this mod's/a pack's own {@code items.lang} loads under, else a prettified raw
     * fallback - {@code common.i18n.NativeNames}' shared two-tier probe (R1 fix: the previous
     * single-namespace {@code Msg.key("items." + itemId + ".name")} had no existence check and no
     * native-namespace fallback, so a native item resolved to an unregistered translation key the
     * client rendered as the raw key text).
     */
    @Nonnull
    private static Message itemNameMsg(@Nonnull String itemId) {
        return NativeNames.itemNameMsg(itemId);
    }

    /**
     * Ordinary output landed OUTSIDE a live session (an unattended gather's replayed roll pass, a
     * press-F custody retrieve): count it on the shared HUD's row for that item ({@code
     * ziggfreed-common}'s {@code ui.hud.panel.HudPanels#itemMoved}). The row is the library's and needs
     * nothing from this mod: it names and pictures the item from the id alone, keeps a running total
     * since it came up, and fades a few seconds after the last gain, since there is no session
     * ledger here for it to belong to. Nothing here reaches the notification feed, because a notice
     * that repeats every cycle pins that feed: the client drains it strictly oldest first and
     * merging into an entry refreshes it in place, so an item notice landing every few seconds held
     * the head of the feed for a whole session. Called from {@link #applyGatherGrantResult} and
     * {@link #notifyRetrieved}. Never throws.
     */
    static void notifyItemGain(@Nonnull PlayerRef playerRef, @Nonnull String itemId, int quantity) {
        try {
            HudPanels.itemMoved(playerRef, itemId, quantity);
        } catch (Throwable t) {
            Log.fine("STATION item-gain row failed: " + t.getMessage());
        }
    }

    /**
     * Ordinary output landed DURING a live session: count the item's row at this run's own running
     * total for it ({@code s.producedItems}, already merged by the caller BEFORE this is called) -
     * decision (2026-09-09): the row and the end-of-session ledger ({@link #ledgerRows}) must read
     * the same number off the same tracked total, never a second accumulation of the library's own.
     * Held ({@link HudRowDisplay#held()}) so the row survives the whole run rather than fading
     * mid-session and taking its total with it; {@link #stop} fades every row this run put up,
     * together, once the run ends. Called from {@link #applyGrantResult} (via {@link
     * #grantBonusOutputItems}) and {@code StationStepHandlers.ProduceHandler} (same package). Never
     * throws.
     */
    static void notifyItemGain(@Nonnull StationSession s, @Nonnull String itemId) {
        if (s.playerRef == null) {
            return;
        }
        try {
            int total = s.producedItems.getOrDefault(itemId, 0);
            HudPanels.itemTotalled(s.playerRef, HudPanels.itemRowId(itemId), itemId, total,
                    sessionRowLinger(HudRowDisplay.NONE, s.stopped.get()));
        } catch (Throwable t) {
            Log.fine("STATION item-gain row failed: " + t.getMessage());
        }
    }

    /**
     * A working player's own reading of the run: one row per session, on the same shared left
     * panel - idle-practice and authored-Steps-program cycles included, since {@link
     * StationSession#cyclesDone} counts every one of them the same way. The row id is the station's
     * own id (this mod's vocabulary, not the library's), the label its localized name ({@link
     * #stationNameMsg}), and the fill is how many more cycles the resolved conversion's pile can
     * still feed out of how many it could feed the moment this session engaged ({@link
     * StationSession#feedableCyclesAtStart}) - full at engage, draining as the pile runs down, and
     * back up when someone tops the station off mid-run, since the denominator never moves. A
     * session with no resolved conversion to read a pile from (idle practice, or a Steps program)
     * has {@code feedableCyclesAtStart} 0, which a {@link HudBarReading} with a non-positive maximum
     * always reads as full: idle practice moves only its cycle count, and a Steps program's
     * completed pass reads full here, its beats having filled the bar on the way
     * ({@link #notifySessionBeat}). No bar-end captions - a cycle count has no natural scale words.
     *
     * <p>The row's own number is {@link StationSession#cyclesDone} OUTRIGHT (decision 2026-09-09:
     * the same total the summary reports, never a re-accumulated delta), worded {@code "Cycles: N"}
     * ({@link #SESSION_CYCLES_KEY}) rather than the panel's plain "+N" - a cycle count is not a
     * gain. Held so the row survives the whole run; {@link #stop} fades it, together with every
     * other row this run put up, once the run ends. Never throws.
     */
    static void notifySessionCycle(@Nonnull StationSession s, int remainingCycles) {
        moveSessionRow(s, new HudBarReading(remainingCycles, s.feedableCyclesAtStart));
    }

    /**
     * A Steps program's pass is holding on a beat: the same row {@link #notifySessionCycle} moves,
     * its fill {@code beatsDone} out of the {@code beats} the program walks, so a ritual's bar
     * fills a step per beat, empty as its first beat plays and full once its last ends (the
     * completed pass, through {@link #notifySessionCycle}). Each pass starts over, so the greater
     * table's queue fills it once per piece. The cycle count stays where it is. Called from the
     * authored-program {@code dispatchProgram}. Never throws.
     */
    static void notifySessionBeat(@Nonnull StationSession s, int beatsDone, int beats) {
        moveSessionRow(s, new HudBarReading(beatsDone, beats));
    }

    /**
     * Seeds the session-progress row at engage, before any cycle has completed: the same row
     * {@link #notifySessionCycle} moves, at zero cycles, so the player sees their run's row the
     * instant they start rather than only after the first cycle lands. It reads full-out-of-full
     * for a station that drains a pile, and empty out of {@code programBeats} for a Steps program
     * (0 for any other session), whose beats then fill it ({@link #notifySessionBeat}).
     */
    static void seedSessionRow(@Nonnull StationSession s, int programBeats) {
        moveSessionRow(s, programBeats > 0
                ? new HudBarReading(0, programBeats)
                : new HudBarReading(s.feedableCyclesAtStart, s.feedableCyclesAtStart));
    }

    /** The one {@code HudPanels#totalled} call the session row's movers share. Never throws. */
    private static void moveSessionRow(@Nonnull StationSession s, @Nonnull HudBarReading reading) {
        try {
            StationAsset asset = StationCatalog.getInstance().getStation(s.stationId);
            if (asset == null) {
                return;
            }
            HudPanels.totalled(s.playerRef, s.stationId, s.cyclesDone, reading,
                    sessionRowLinger(HudRowDisplay.of(stationNameMsg(asset), null, null, SESSION_ROW_ORDER)
                            .counting(SESSION_CYCLES_KEY), s.stopped.get()));
        } catch (Throwable t) {
            Log.fine("STATION session-progress row failed: " + t.getMessage());
        }
    }

    /**
     * A lucky find OUTSIDE a live session (an unattended gather's replayed roll pass): its own gold
     * row per item, alongside the ordinary running-count row {@link #notifyItemGain} keeps for the
     * same item - it is rare, and the words that make it worth pointing out (the nine-locale
     * {@code ui.station.summary.lucky} suffix, the same {@code Msg.cat} composition {@link
     * #ledgerRows} builds for the end-of-session ledger row, the whole line {@link #GOLD}) have no
     * home on a row that names the item and nothing else. Routed through {@code ziggfreed-common}'s
     * caller-named {@code HudPanels#itemMoved} on {@link #luckyFindRowId} - this mod's own row, never
     * the library's {@code item:} one - so the row still pictures and names the item like any other;
     * only the label says more. Called from {@link #applyGatherGrantResult}. Never throws.
     */
    static void notifyLuckyFind(@Nonnull PlayerRef playerRef, @Nonnull String itemId, int quantity) {
        try {
            Message line = Msg.cat(RpgMsg.tr("ui.station.gain.produced", itemNameMsg(itemId), quantity),
                    Msg.raw(" "), RpgMsg.tr("ui.station.summary.lucky")).color(GOLD);
            HudPanels.itemMoved(playerRef, luckyFindRowId(itemId), itemId, quantity,
                    new HudRowDisplay(line, null, null, null, null, null, null, null));
        } catch (Throwable t) {
            Log.fine("STATION lucky-find row failed: " + t.getMessage());
        }
    }

    /**
     * A lucky find DURING a live session: as the sessionless {@link #notifyLuckyFind}'s per-find
     * flavor line (worded with {@code grantedQuantity}, this grant's own amount - per-move flavor
     * text describing what just happened), but the row's own number is this run's running lucky-find
     * total for the item ({@code s.luckItems}, already merged by the caller BEFORE this is called),
     * matching what {@link #ledgerRows} reports for the same item at the end of the run. Held so the
     * row survives the whole run; {@link #stop} fades it, together with every other row this run put
     * up, once the run ends. Called from {@link #applyGrantResult}. Never throws.
     */
    static void notifyLuckyFind(@Nonnull StationSession s, @Nonnull String itemId, int grantedQuantity) {
        if (s.playerRef == null) {
            return;
        }
        try {
            Message line = Msg.cat(RpgMsg.tr("ui.station.gain.produced", itemNameMsg(itemId), grantedQuantity),
                    Msg.raw(" "), RpgMsg.tr("ui.station.summary.lucky")).color(GOLD);
            int total = s.luckItems.getOrDefault(itemId, 0);
            HudPanels.itemTotalled(s.playerRef, luckyFindRowId(itemId), itemId, total,
                    sessionRowLinger(new HudRowDisplay(line, null, null, null, null, null, null, null),
                            s.stopped.get()));
        } catch (Throwable t) {
            Log.fine("STATION lucky-find row failed: " + t.getMessage());
        }
    }

    /**
     * How long a row this run reports stays on the shared panel: held while the run is live, so its
     * ledger never fades on a clock mid-session, and lingering only {@link #SESSION_ROW_FADE_MS} once
     * the run has stopped. A report can land AFTER {@link #stop} sent the run's rows away: a
     * non-looping program's last pass stops the session inside its own dispatch and the session row
     * moves once that dispatch returns, and a Completion-trigger grant lands inside {@code stop}
     * itself. A held report there would bring the row back with no expiry at all, so it shows its
     * final number and fades with the rest instead.
     */
    @Nonnull
    static HudRowDisplay sessionRowLinger(@Nonnull HudRowDisplay display, boolean stopped) {
        if (!stopped) {
            return display.held();
        }
        return new HudRowDisplay(display.label(), display.icon(), display.color(), display.order(),
                SESSION_ROW_FADE_MS, display.leadCaption(), display.trailCaption(), display.countKey());
    }

    /** Sends every held row this run put on the shared HUD panel away together. Never throws. */
    private static void fadeSessionRows(@Nullable PlayerRef playerRef) {
        try {
            HudPanels.fadeAll(playerRef, SESSION_ROW_FADE_MS);
        } catch (Throwable t) {
            Log.fine("STATION session-row fade failed: " + t.getMessage());
        }
    }

    /** The row a lucky find of {@code itemId} moves: this mod's own vocabulary, never the library's {@code item:} row. */
    @Nonnull
    private static String luckyFindRowId(@Nonnull String itemId) {
        return "rpgstations:lucky_find:" + itemId;
    }

    /**
     * A retrieve that landed: every stack is counted on the shared HUD's item rows
     * ({@link #notifyItemGain}), and the native pickup cue plays ONCE, 3D at the station block
     * ({@code PickupMimic#playPickupSfx}, the sound alone, no feed entry), so taking the materials
     * out still sounds like picking them up and the panel shows what was taken. Never throws.
     */
    private static void notifyRetrieved(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef, @Nonnull List<ItemStack> stacks, int blockX, int blockY, int blockZ) {
        if (stacks.isEmpty() || !ref.isValid()) {
            return;
        }
        for (ItemStack stack : stacks) {
            notifyItemGain(playerRef, stack.getItemId(), stack.getQuantity());
        }
        PickupMimic.playPickupSfx(ref, store, new Vector3d(blockX + 0.5, blockY + 0.5, blockZ + 0.5));
    }

    /** Package-private: {@link StationRefusals}' notices and {@code StationStructures}' pattern toasts ride the same yellow notification. */
    static void toast(@Nonnull PlayerRef playerRef, @Nonnull Message message) {
        Notify.def(playerRef, message.color(Color.YELLOW));
    }

    /** The stop-toast key for a reason, or null for reasons that toast nothing. */
    @Nullable
    private static String stopReasonKey(@Nonnull StopReason reason) {
        return switch (reason) {
            case PLAYER_EXIT -> "ui.station.stop.player";
            case MOVED -> "ui.station.stop.moved";
            case DAMAGED -> "ui.station.stop.damaged";
            case OUT_OF_INPUTS -> "ui.station.stop.out_of_inputs";
            case INVENTORY_FULL -> "ui.station.stop.inventory_full";
            case SESSION_CAP -> "ui.station.stop.session_cap";
            case STATION_GONE -> "ui.station.stop.station_gone";
            case TOOL_CHANGED -> "ui.station.stop.tool_changed";
            case TOOL_BROKEN -> "ui.station.stop.tool_broke";
            case FEATURE_DISABLED -> "ui.station.locked";
            case STEP_FAILED -> "ui.station.stop.step_failed";
            case RITUAL_COMPLETE -> "ui.station.stop.complete";
            case ENHANCE_CAPPED -> "ui.station.stop.capped";
            case INPUTS_EXHAUSTED -> "ui.station.stop.inputs_exhausted";
            case ANCHOR_LOST -> "ui.station.stop.anchor_lost";
            case PATH_BLOCKED -> "ui.station.stop.path_blocked";
            case SOCKET_LOST -> "ui.station.socket_lost";
            case STRUCTURE_LOST -> "ui.station.structure_lost";
            default -> null;
        };
    }

    /** Engine feature toggle, backed by {@code RpgStationsSettingsAsset.Enabled} (design section 4.6). */
    private static boolean stationsEnabled() {
        return SettingsCatalog.getInstance().current().isEnabled();
    }

    /**
     * The held-tool heartbeat gate's PURE decision: given whether the held item currently
     * matches the station's {@link StationAsset.Tool} gate and whether it reports broken,
     * decides which {@link StopReason} (if any) the heartbeat should raise.
     */
    @Nullable
    static StopReason toolGateStopReason(boolean matches, boolean broken) {
        if (!matches) {
            return StopReason.TOOL_CHANGED;
        }
        if (broken) {
            return StopReason.TOOL_BROKEN;
        }
        return null;
    }

    /**
     * The mount-mode heartbeat's PURE decision - generic over EITHER {@code Hold.Mount} surface
     * (design 9.2): both the Block route (native {@code BlockMountAPI}) and the Entity route (a
     * spawned anchor) attach the SAME {@code MountedComponent} type to the player, so one native
     * {@code isMounted} read serves both; the caller passes {@code s.seatMode || s.entityMountMode}
     * as {@code seatMode}. Kept under its original name (tested, byte-stable) rather than renamed
     * out from under its existing coverage.
     */
    static boolean seatModeShouldStop(boolean seatMode, boolean mounted) {
        return seatMode && !mounted;
    }

    /**
     * One drain's whole points: {@code amount} times the worker's wear {@code scale}, its fraction paid through the
     * shared {@link StochasticCount} rule (the whole part always, the rest as the chance of one more). The authored
     * amount untouched at the neutral scale, so a drain no ladder names wears exactly as authored.
     */
    static int wearAmount(int amount, double scale) {
        if (amount <= 0 || scale == ContributionScale.NEUTRAL_SCALE) {
            return Math.max(0, amount);
        }
        return StochasticCount.resolve(amount * scale, () -> ThreadLocalRandom.current().nextDouble());
    }

    /**
     * Opt-in held-tool durability drain: reduces the ACTIVE HOTBAR item's durability by
     * {@code amount}, mirroring the native gathering-tool wear call shape.
     */
    private static void drainHeldToolDurability(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
                                                @Nonnull Player player, int amount) {
        if (amount <= 0) {
            return;
        }
        try {
            if (!ItemUtils.canDecreaseItemStackDurability(ref, store)) {
                return;
            }
            ItemStack held = PlayerAccess.activeHotbarItem(player);
            if (held == null || held.isEmpty() || held.isUnbreakable() || held.isBroken()) {
                return;
            }
            InventoryComponent.Hotbar hotbar = store.getComponent(ref, InventoryComponent.Hotbar.getComponentType());
            if (hotbar == null || hotbar.getActiveSlot() == InventoryComponent.INACTIVE_SLOT_INDEX) {
                return;
            }
            ItemUtils.updateItemStackDurability(ref, held, hotbar.getInventory(), hotbar.getActiveSlot(), -amount, store);
        } catch (Throwable t) {
            Log.fine("STATION durability drain failed: " + t.getMessage());
        }
    }

    /**
     * True when the player's HELD item satisfies the station's {@link StationAsset.Tool} gate.
     * A null group (or no non-blank route) means no requirement. Match = ANY of the three
     * NATIVE routes.
     */
    static boolean heldToolMatches(@Nonnull Player player, @Nullable StationAsset.Tool tool) {
        if (tool == null) {
            return true;
        }
        Map<String, String[]> tags = tool.getTags();
        String[] ids = tool.getIds();
        StationAsset.Tool.Gather gather = tool.getGather();
        boolean hasTags = tags != null && !tags.isEmpty();
        boolean hasGather = gather != null && gather.getGatherType() != null && !gather.getGatherType().isBlank();
        boolean hasIds = hasNonBlank(ids);
        if (!hasTags && !hasGather && !hasIds) {
            return true;
        }
        ItemStack held = PlayerAccess.activeHotbarItem(player);
        Item item = held != null ? held.getItem() : null;
        String heldId = item != null ? item.getId() : null;
        if (item == null || heldId == null) {
            return false;
        }
        if (hasIds && idsMatch(heldId, ids)) {
            return true;
        }
        if (hasTags && tagsMatch(item, tags)) {
            return true;
        }
        return hasGather && gatherMatches(item, gather);
    }

    /** Fallback id route: an exact id OR a case-insensitive underscore-separated id SEGMENT. */
    private static boolean idsMatch(@Nonnull String heldId, @Nonnull String[] ids) {
        String[] segments = null;
        for (String candidate : ids) {
            if (candidate == null || candidate.isBlank()) {
                continue;
            }
            if (candidate.equalsIgnoreCase(heldId)) {
                return true;
            }
            if (segments == null) {
                segments = heldId.split("_");
            }
            for (String segment : segments) {
                if (segment.equalsIgnoreCase(candidate)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Native-tag route: a non-empty case-insensitive intersection with the held item's raw tags. */
    private static boolean tagsMatch(@Nonnull Item item, @Nonnull Map<String, String[]> required) {
        AssetExtraInfo.Data data = item.getData();
        if (data == null) {
            return false;
        }
        Map<String, String[]> raw = data.getRawTags();
        if (raw == null || raw.isEmpty()) {
            return false;
        }
        for (Map.Entry<String, String[]> req : required.entrySet()) {
            String key = req.getKey();
            String[] wanted = req.getValue();
            if (key == null || wanted == null || wanted.length == 0) {
                continue;
            }
            String[] have = rawTagValues(raw, key);
            if (have == null) {
                continue;
            }
            for (String want : wanted) {
                if (want == null) {
                    continue;
                }
                for (String h : have) {
                    if (want.equalsIgnoreCase(h)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Case-insensitive key lookup into a raw-tags map (direct hit first, then a scan). */
    @Nullable
    private static String[] rawTagValues(@Nonnull Map<String, String[]> raw, @Nonnull String key) {
        String[] direct = raw.get(key);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, String[]> e : raw.entrySet()) {
            if (key.equalsIgnoreCase(e.getKey())) {
                return e.getValue();
            }
        }
        return null;
    }

    /** Functional gather route: a matching {@code GatherType} whose {@code Power} clears {@code MinPower}. */
    private static boolean gatherMatches(@Nonnull Item item, @Nonnull StationAsset.Tool.Gather gather) {
        ItemTool itemTool = item.getTool();
        if (itemTool == null) {
            return false;
        }
        ItemToolSpec[] specs = itemTool.getSpecs();
        if (specs == null) {
            return false;
        }
        String wantType = gather.getGatherType();
        double minPower = gather.getMinPower() != null ? gather.getMinPower() : 0.0;
        for (ItemToolSpec spec : specs) {
            if (spec == null || spec.getGatherType() == null) {
                continue;
            }
            if (spec.getGatherType().equalsIgnoreCase(wantType) && spec.getPower() >= minPower) {
                return true;
            }
        }
        return false;
    }

    /** True when {@code values} holds at least one non-blank entry. */
    private static boolean hasNonBlank(@Nullable String[] values) {
        if (values == null) {
            return false;
        }
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return true;
            }
        }
        return false;
    }
}
