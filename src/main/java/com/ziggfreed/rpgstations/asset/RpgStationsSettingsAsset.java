package com.ziggfreed.rpgstations.asset;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntSupplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.assetstore.AssetExtraInfo;
import com.hypixel.hytale.assetstore.codec.AssetBuilderCodec;
import com.hypixel.hytale.assetstore.map.DefaultAssetMap;
import com.hypixel.hytale.assetstore.map.JsonAssetWithMap;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.ziggfreed.common.asset.EditorSchema;
import com.ziggfreed.common.codec.InheritMapCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.schema.metadata.ui.UIEditor;
import com.hypixel.hytale.codec.schema.metadata.ui.UIEditorSectionStart;

/**
 * RpgStations' single engine-settings asset - design section 4.6: {@code
 * Server/RpgStations/Settings/Settings.json}, ONE fixed id ({@link #ID}), jar default (this
 * jar ships {@code Settings.json} with every leaf explicit) plus pack-overridable (a pack layers
 * its own {@code Settings.json} over the jar default via the normal Pattern-A store merge - the
 * mob-scaling asset-codec-config paradigm; no loose Gson blob; the server owner's settings.json lands over it leaf by
 * leaf, see {@code owner.RpgStationsOwnerMenu}). Independently composable, orthogonal knobs throughout.
 *
 * <pre>{@code
 * {
 *   "Enabled": true,
 *   "SummaryHud": { "Enabled": true, "Position": "TopCenter", "OffsetY": 120, "TtlMs": 6000 },
 *   "Limits": { "MaxSessionsPerWorld": 60, "MaxPuppetsPerWorld": 40, "MaxStashesPerSection": 8 },
 *   "Moments": { "Refused": { "Sounds": ["SFX_Generic_Crafting_Failed"] } },
 *   "Refusals": { "RepeatWindowMs": 1500 }
 * }
 * }</pre>
 *
 * <p>{@code Moments} is the ENGINE-WIDE default cue layer: a moment id to {@link Presentation}
 * map that sits UNDER every action's own {@code Moments} entry for the same id, per leaf (the
 * action's authored leaves win, its omitted leaves fall through to here), so a moment no action
 * dressed still plays. The jar ships one entry, the bare {@code Refused} cue every turned-away
 * press answers with; {@code station.StationRefusals} documents how a per-reason
 * {@code Refused:<Reason>} entry stacks on it. Every id is written {@code Is_Like_This} and
 * matched case-insensitively.
 */
public final class RpgStationsSettingsAsset
        implements JsonAssetWithMap<String, DefaultAssetMap<String, RpgStationsSettingsAsset>> {

    /** The one fixed id every {@code Settings.json} decodes to, regardless of authored filename casing. */
    public static final String ID = "settings";

    private String id;
    private AssetExtraInfo.Data data;

    @Nullable private Boolean enabled;
    @Nullable private SummaryHud summaryHud;
    @Nullable private Limits limits;
    @Nullable private Map<String, Presentation> moments;
    @Nullable private Refusals refusals;
    @Nullable private Notices notices;
    @Nullable private Page page;

    public static final AssetBuilderCodec<String, RpgStationsSettingsAsset> CODEC = AssetBuilderCodec.builder(
                    RpgStationsSettingsAsset.class,
                    RpgStationsSettingsAsset::new,
                    Codec.STRING,
                    (a, id) -> a.id = id == null ? ID : id.toLowerCase(Locale.ROOT),
                    a -> a.id,
                    (a, extra) -> a.data = extra,
                    a -> a.data)
            .append(new KeyedCodec<>("Name", Codec.STRING, false),
                    (a, name) -> { /* no-op - id already comes from the filename */ },
                    a -> a.id)
            .documentation("Ignored - the settings asset id is always the fixed 'settings' id, not this key. Kept as a schema field for editor display only.").add()
            .appendInherited(new KeyedCodec<>("Enabled", Codec.BOOLEAN, false),
                    (a, v) -> a.enabled = v, a -> a.enabled, (a, parent) -> a.enabled = parent.enabled)
            .documentation("The engine master switch; false disables the whole RpgStations engine at the SettingsCatalog check. Reader-defaults to true.")
            .metadata(new UIEditorSectionStart("Engine"))
            .metadata(EditorSchema.defaultValue(true)).add()
            .appendInherited(new KeyedCodec<>("SummaryHud", SummaryHud.CODEC, false),
                    (a, v) -> a.summaryHud = v, a -> a.summaryHud, (a, parent) -> a.summaryHud = parent.summaryHud)
            .documentation("The end-of-session summary panel's layout and lifetime.")
            .metadata(new UIEditorSectionStart("Summary HUD")).add()
            .appendInherited(new KeyedCodec<>("Limits", Limits.CODEC, false),
                    (a, v) -> a.limits = v, a -> a.limits, (a, parent) -> a.limits = parent.limits)
            .documentation("Ceilings a server owner can set on what this engine is allowed to have live at once (sessions and puppets per world, placed-input stashes per chunk section), plus the unattended pass's per-world visit interval and a ceiling on how many accrued unattended cycles one gather pays. Absent, or any ceiling leaf left null, means unlimited; the interval defaults to 1000ms.")
            .metadata(new UIEditorSectionStart("Limits")).add()
            .appendInherited(new KeyedCodec<>("Moments",
                            new InheritMapCodec<>(Presentation.CODEC, LinkedHashMap::new), false),
                    (a, v) -> a.moments = v, a -> a.moments, (a, parent) -> a.moments = parent.moments)
            .documentation("Engine-wide default cues, keyed by moment id exactly like an action's own Moments (Cycle/Swing/Impact/Completion/Ready/Overdone, Refused and Refused:<Reason>, or a Step:/Cue: id); ids are written Is_Like_This and matched case-insensitively. An entry here sits UNDER every action's entry for the same id, per leaf: the action's authored leaves win and the leaves it omits fall through to this one, so a moment no action dressed still plays. The Refused entries are what a turned-away press answers with, and they resolve nearest-first per leaf: the action's Refused:<Reason>, the action's Refused, this map's Refused:<Reason>, then this map's Refused. An authored empty Sounds array means silence and is different from leaving the key out, which falls through. A refusal cue plays at once: a DelayMs on it, or on one of its Sounds, is read as zero. Under native Parent the map merges PER MOMENT ID.")
            .metadata(new UIEditorSectionStart("Moments")).add()
            .appendInherited(new KeyedCodec<>("Refusals", Refusals.CODEC, false),
                    (a, v) -> a.refusals = v, a -> a.refusals, (a, parent) -> a.refusals = parent.refusals)
            .documentation("How a turned-away press is answered when the same player repeats it: the repeat window inside which the same reason at the same block is answered by its sound alone.")
            .metadata(new UIEditorSectionStart("Refusals")).add()
            .appendInherited(new KeyedCodec<>("Notices", Notices.CODEC, false),
                    (a, v) -> a.notices = v, a -> a.notices, (a, parent) -> a.notices = parent.notices)
            .documentation("Whether a station tells the player whose work it is when that work reaches a point: a round finished, the work ended, a pile worked with nobody there ran dry, a queue moved on with pieces waiting. The telling is the shared library's WorkNotice moment, which another mod answers (a chime, a compass mark); this engine shows nothing itself. On unless written.")
            .metadata(new UIEditorSectionStart("Notices")).add()
            .appendInherited(new KeyedCodec<>("Page", Page.CODEC, false),
                    (a, v) -> a.page = v, a -> a.page, (a, parent) -> a.page = parent.page)
            .documentation("The station page (the readout a worker opens at a station with an empty hand and a crouched press): how many finds each worker's log keeps.")
            .metadata(new UIEditorSectionStart("Station page")).add()
            .build();

    public RpgStationsSettingsAsset() {
    }

    /** Java-side construction path; sets the same fields the codec fills. */
    @Nonnull
    public static RpgStationsSettingsAsset of(@Nullable Boolean enabled, @Nullable SummaryHud summaryHud) {
        return of(enabled, summaryHud, null);
    }

    /** Java-side construction path; sets the same fields the codec fills. */
    @Nonnull
    public static RpgStationsSettingsAsset of(@Nullable Boolean enabled, @Nullable SummaryHud summaryHud,
            @Nullable Limits limits) {
        return of(enabled, summaryHud, limits, null, null);
    }

    /** Java-side construction path carrying the engine-wide default cues and the refusal knobs too. */
    @Nonnull
    public static RpgStationsSettingsAsset of(@Nullable Boolean enabled, @Nullable SummaryHud summaryHud,
            @Nullable Limits limits, @Nullable Map<String, Presentation> moments, @Nullable Refusals refusals) {
        RpgStationsSettingsAsset a = new RpgStationsSettingsAsset();
        a.id = ID;
        a.enabled = enabled;
        a.summaryHud = summaryHud;
        a.limits = limits;
        a.moments = moments;
        a.refusals = refusals;
        return a;
    }

    /**
     * The built-in, zero-authoring default (every leaf reader-defaulted, used before any asset
     * loads). Limits are absent by default: an unset ceiling is unlimited, so a server that never
     * touches this group behaves exactly as it did before the group existed.
     */
    @Nonnull
    public static RpgStationsSettingsAsset defaults() {
        return of(true, SummaryHud.of(true, null, null, null), null);
    }

    @Override
    public String getId() {
        return id;
    }

    @Nullable
    public Boolean getEnabled() {
        return enabled;
    }

    /** {@link #enabled}, reader-defaulted to {@code true} when null (the engine stays live by default). */
    public boolean isEnabled() {
        return enabled == null || enabled;
    }

    @Nullable
    public SummaryHud getSummaryHud() {
        return summaryHud;
    }

    /** The per-world ceilings, or {@code null} when the owner authored none (everything unlimited). */
    @Nullable
    public Limits getLimits() {
        return limits;
    }

    /**
     * The engine-wide default cue layer, keyed by moment id AS AUTHORED (the engine holds it in a
     * case-insensitive map where it reads it, exactly as it does an action's map); {@code null}
     * when none is authored.
     */
    @Nullable
    public Map<String, Presentation> getMoments() {
        return moments;
    }

    /** The refusal knobs, or {@code null} when the owner authored none (every leaf reader-defaulted). */
    @Nullable
    public Refusals getRefusals() {
        return refusals;
    }

    /** The station-page knobs, or {@code null} when the owner authored none (every leaf reader-defaulted). */
    @Nullable
    public Page getPage() {
        return page;
    }

    /** {@link Page#effectiveLogKeep()} over {@link #getPage()}, the reader default when the group is absent. */
    public int effectiveLogKeep() {
        return page != null ? page.effectiveLogKeep() : Page.DEFAULT_LOG_KEEP;
    }

    /** {@link Refusals#effectiveRepeatWindowMs()} over {@link #getRefusals()}, the reader default when the group is absent. */
    public long effectiveRefusalRepeatWindowMs() {
        return refusals != null ? refusals.effectiveRepeatWindowMs() : Refusals.DEFAULT_REPEAT_WINDOW_MS;
    }

    /** The notice knobs, or {@code null} when the owner authored none (notices on). */
    @Nullable
    public Notices getNotices() {
        return notices;
    }

    /** Does a station tell its worker when their work reaches a point? On unless the owner switched it off. */
    public boolean noticesEnabled() {
        return notices == null || notices.isEnabled();
    }

    /**
     * Whether a station raises the shared library's WorkNotice moment for the player whose work it is (a round
     * finished, the work ended, an unattended pile ran dry, a queue moved on). One switch, in its own group so a later
     * notice knob has a home beside it.
     */
    public static final class Notices {

        @Nullable protected Boolean enabled;

        public static final BuilderCodec<Notices> CODEC = BuilderCodec.builder(Notices.class, Notices::new)
                .appendInherited(new KeyedCodec<>("Enabled", Codec.BOOLEAN, false),
                        (o, v) -> o.enabled = v, o -> o.enabled, (o, p) -> o.enabled = p.enabled)
                .documentation("False: no station tells anyone when their work reaches a point, so nothing that answers a WorkNotice (a chime, a mark) ever goes off. True unless written.")
                .metadata(EditorSchema.defaultValue(true)).add()
                .build();

        @Nonnull
        public static Notices of(@Nullable Boolean enabled) {
            Notices n = new Notices();
            n.enabled = enabled;
            return n;
        }

        @Nullable
        public Boolean getEnabled() {
            return enabled;
        }

        /** {@link #enabled} reader-defaulted to {@code true}. */
        public boolean isEnabled() {
            return enabled == null || enabled;
        }
    }

    /**
     * The station page's knobs. {@link #logKeep} is how many finds a worker's saved log keeps for each log section,
     * the oldest dropped as a newer one is written (a bound on what is saved, so a section's own {@code Log.Show}
     * can only show fewer). Defaults to {@value #DEFAULT_LOG_KEEP}.
     */
    public static final class Page {

        /** The {@link #logKeep} reader default. */
        public static final int DEFAULT_LOG_KEEP = 25;

        /** The most a log may keep, whatever is authored: the log is saved with the player, so it stays small. */
        public static final int MAX_LOG_KEEP = 200;

        @Nullable protected Integer logKeep;

        public static final BuilderCodec<Page> CODEC = BuilderCodec.builder(Page.class, Page::new)
                .appendInherited(new KeyedCodec<>("LogKeep", Codec.INTEGER, false),
                        (o, v) -> o.logKeep = v, o -> o.logKeep, (o, p) -> o.logKeep = p.logKeep)
                .documentation("How many finds each worker's log keeps for each log section on a station page; once it is full the oldest find is dropped as a new one is written. A section can show fewer, never more. Null (the default) means 25; the most is 200.")
                .addValidator(CodecWarnValidators.positive("Page.LogKeep should be positive.")).add()
                .build();

        @Nonnull
        public static Page of(@Nullable Integer logKeep) {
            Page p = new Page();
            p.logKeep = logKeep;
            return p;
        }

        @Nullable
        public Integer getLogKeep() {
            return logKeep;
        }

        /** {@link #logKeep} with the reader default, held between 1 and {@value #MAX_LOG_KEEP}. */
        public int effectiveLogKeep() {
            return logKeep == null || logKeep <= 0 ? DEFAULT_LOG_KEEP : Math.min(logKeep, MAX_LOG_KEEP);
        }
    }

    /**
     * How a turned-away press is answered when the same player repeats it. One knob today, in its
     * own group so a later refusal knob has a home beside it rather than a prefix.
     *
     * <p>{@link #repeatWindowMs} is the window inside which a REPEAT - the same reason, by the same
     * player, at the same block - is answered by its sound alone: no second notice stacks on the
     * first, no second particle burst or camera shake, no second event for a listener. The sound
     * still plays on every press, so the station always answers audibly. Defaults to
     * {@value #DEFAULT_REPEAT_WINDOW_MS}ms; {@code 0} disables the throttle (every press is
     * answered in full), which is the arithmetic meaning of a zero-width window rather than a
     * separate switch.
     */
    public static final class Refusals {

        /** The {@link #repeatWindowMs} reader default: a repeat inside a second and a half is a mashed key. */
        public static final long DEFAULT_REPEAT_WINDOW_MS = 1500L;

        @Nullable protected Long repeatWindowMs;

        public static final BuilderCodec<Refusals> CODEC = BuilderCodec.builder(Refusals.class, Refusals::new)
                .appendInherited(new KeyedCodec<>("RepeatWindowMs", Codec.LONG, false),
                        (o, v) -> o.repeatWindowMs = v, o -> o.repeatWindowMs,
                        (o, p) -> o.repeatWindowMs = p.repeatWindowMs)
                .documentation("Milliseconds inside which the same player pressing the same station again for the SAME reason is answered by the refusal cue's sound alone: no second notice stacks on the first, no second particle burst or camera shake, and no event for a listening mod. A different reason, or the same reason at another block, always gets the full answer. Null (the default) means 1500; 0 answers every press in full.")
                .addValidator(CodecWarnValidators.nonNegative("Refusals.RepeatWindowMs should not be negative.")).add()
                .build();

        @Nonnull
        public static Refusals of(@Nullable Long repeatWindowMs) {
            Refusals r = new Refusals();
            r.repeatWindowMs = repeatWindowMs;
            return r;
        }

        @Nullable
        public Long getRepeatWindowMs() {
            return repeatWindowMs;
        }

        /**
         * {@link #repeatWindowMs} reader-defaulted: null means {@value #DEFAULT_REPEAT_WINDOW_MS}, a
         * negative value (already a codec warning) reads as {@code 0} - no throttle - rather than as a
         * window that admits nothing.
         */
        public long effectiveRepeatWindowMs() {
            return repeatWindowMs == null ? DEFAULT_REPEAT_WINDOW_MS : Math.max(0L, repeatWindowMs);
        }
    }

    /**
     * Ceilings on what the engine may have live at once - INDEPENDENT knobs, each nullable and
     * each meaning "unlimited" when absent, so an owner can cap one thing without implying
     * anything about the others - plus the unattended pass's per-world visit interval
     * ({@link #unattendedIntervalMs}, a pace knob rather than a ceiling, defaulting to
     * {@value #DEFAULT_UNATTENDED_INTERVAL_MS}ms when absent).
     *
     * <p>The session and puppet caps are scoped PER WORLD: the cost they protect against (session
     * ticking, replicated performer entities) is paid by the players and the tick loop of one
     * world, and a busy hub must not be able to starve a quiet one. The stash cap is scoped PER
     * CHUNK SECTION, because placed input is stored on the block's own chunk section and that is
     * the bound a per-section store can enforce.
     *
     * <p>They differ in what exceeding them DOES, which is a property of the thing being capped, not
     * a mode: a session and a placed-input stash are all-or-nothing, so those two deny the
     * interaction with a localized toast; a puppet is pure presentation, so that one silently
     * degrades to the in-body route the engine already falls back to whenever a spawn fails.
     *
     * <p>{@link #maxUnattendedGatherCycles} is the one PAYOUT ceiling in the group: a server-owner
     * cap on how many accrued unattended cycles ONE gather pays, applied as the min of caps
     * against each action's own {@code Work.Unattended.MaxCycles} ({@link #clampGatherCycles}), so
     * it can only tighten what an action authors, never raise it.
     */
    public static final class Limits {

        /** The {@link #unattendedIntervalMs} reader default: one unattended visit pass per world per second. */
        public static final long DEFAULT_UNATTENDED_INTERVAL_MS = 1000L;

        @Nullable protected Integer maxSessionsPerWorld;
        @Nullable protected Integer maxPuppetsPerWorld;
        @Nullable protected Integer maxStashesPerSection;
        @Nullable protected Long unattendedIntervalMs;
        @Nullable protected Integer maxUnattendedGatherCycles;
        @Nullable protected Integer retiredMaxCustodyClaimsPerWorld;

        public static final BuilderCodec<Limits> CODEC = BuilderCodec.builder(Limits.class, Limits::new)
                .appendInherited(new KeyedCodec<>("MaxSessionsPerWorld", Codec.INTEGER, false),
                        (o, v) -> o.maxSessionsPerWorld = v, o -> o.maxSessionsPerWorld,
                        (o, p) -> o.maxSessionsPerWorld = p.maxSessionsPerWorld)
                .documentation("The most work sessions that may run at once in ONE world. A press that would exceed it is denied with a localized toast, and the station is left untouched. Null (the default) means unlimited.")
                .addValidator(CodecWarnValidators.positive("Limits.MaxSessionsPerWorld should be positive.")).add()
                .appendInherited(new KeyedCodec<>("MaxPuppetsPerWorld", Codec.INTEGER, false),
                        (o, v) -> o.maxPuppetsPerWorld = v, o -> o.maxPuppetsPerWorld,
                        (o, p) -> o.maxPuppetsPerWorld = p.maxPuppetsPerWorld)
                .documentation("The most live puppets (an action's Puppet group: the spawned, network-replicated figure that performs the work in the player's place) that may exist at once in ONE world. Past it a session still starts and runs normally, it simply performs in the player's own body instead of spawning a puppet - the same graceful fallback a failed spawn already takes. Null (the default) means unlimited.")
                .addValidator(CodecWarnValidators.positive("Limits.MaxPuppetsPerWorld should be positive.")).add()
                .appendInherited(new KeyedCodec<>("MaxStashesPerSection", Codec.INTEGER, false),
                        (o, v) -> o.maxStashesPerSection = v, o -> o.maxStashesPerSection,
                        (o, p) -> o.maxStashesPerSection = p.maxStashesPerSection)
                .documentation("The most blocks in ONE chunk section (a 32x32x32 cube) that may hold placed station input at once. Placing into a station that already holds material always works (it tops the existing store up); only a placement that would CREATE a new one past the ceiling is denied, with a localized toast. A multiblock structure's own activation mark never counts against it. Null (the default) means unlimited.")
                .addValidator(CodecWarnValidators.positive("Limits.MaxStashesPerSection should be positive.")).add()
                .appendInherited(new KeyedCodec<>("UnattendedIntervalMs", Codec.LONG, false),
                        (o, v) -> o.unattendedIntervalMs = v, o -> o.unattendedIntervalMs,
                        (o, p) -> o.unattendedIntervalMs = p.unattendedIntervalMs)
                .documentation("How often, in milliseconds, ONE world's unattended pass runs (visiting placed-input stations whose action authors Work.Unattended and settling any cycles world game time has earned them). Null (the default) means 1000. Raising it makes unattended stations settle in coarser bursts; the math is the same either way.")
                .addValidator(CodecWarnValidators.positive("Limits.UnattendedIntervalMs should be positive.")).add()
                .appendInherited(new KeyedCodec<>("MaxUnattendedGatherCycles", Codec.INTEGER, false),
                        (o, v) -> o.maxUnattendedGatherCycles = v, o -> o.maxUnattendedGatherCycles,
                        (o, p) -> o.maxUnattendedGatherCycles = p.maxUnattendedGatherCycles)
                .documentation("A server-owner ceiling on how many accrued unattended cycles ONE gather pays out. The effective ceiling is the SMALLER of this and the action's own Work.Unattended.MaxCycles, so it can only tighten what an action authors, never raise it. Null (the default) means no owner ceiling: each action's own knob alone applies.")
                .addValidator(CodecWarnValidators.positive("Limits.MaxUnattendedGatherCycles should be positive.")).add()
                .appendInherited(new KeyedCodec<>("MaxCustodyClaimsPerWorld", Codec.INTEGER, false),
                        (o, v) -> o.retiredMaxCustodyClaimsPerWorld = v, o -> o.retiredMaxCustodyClaimsPerWorld,
                        (o, p) -> o.retiredMaxCustodyClaimsPerWorld = p.retiredMaxCustodyClaimsPerWorld)
                .documentation("Retired and ignored. Placed input is stored on the block's own chunk section, so the bound is per section: author MaxStashesPerSection instead. A value here logs a warning naming that replacement and changes nothing.")
                .add()
                .build();

        @Nonnull
        public static Limits of(@Nullable Integer maxSessionsPerWorld, @Nullable Integer maxPuppetsPerWorld,
                @Nullable Integer maxStashesPerSection) {
            return of(maxSessionsPerWorld, maxPuppetsPerWorld, maxStashesPerSection, null);
        }

        @Nonnull
        public static Limits of(@Nullable Integer maxSessionsPerWorld, @Nullable Integer maxPuppetsPerWorld,
                @Nullable Integer maxStashesPerSection, @Nullable Long unattendedIntervalMs) {
            return of(maxSessionsPerWorld, maxPuppetsPerWorld, maxStashesPerSection, unattendedIntervalMs, null);
        }

        @Nonnull
        public static Limits of(@Nullable Integer maxSessionsPerWorld, @Nullable Integer maxPuppetsPerWorld,
                @Nullable Integer maxStashesPerSection, @Nullable Long unattendedIntervalMs,
                @Nullable Integer maxUnattendedGatherCycles) {
            Limits l = new Limits();
            l.maxSessionsPerWorld = maxSessionsPerWorld;
            l.maxPuppetsPerWorld = maxPuppetsPerWorld;
            l.maxStashesPerSection = maxStashesPerSection;
            l.unattendedIntervalMs = unattendedIntervalMs;
            l.maxUnattendedGatherCycles = maxUnattendedGatherCycles;
            return l;
        }

        @Nullable
        public Integer getMaxSessionsPerWorld() {
            return maxSessionsPerWorld;
        }

        @Nullable
        public Integer getMaxPuppetsPerWorld() {
            return maxPuppetsPerWorld;
        }

        /** The per-chunk-section placed-input stash ceiling, or null for unlimited. */
        @Nullable
        public Integer getMaxStashesPerSection() {
            return maxStashesPerSection;
        }

        /** The per-world unattended-pass interval in ms, or null for the reader default. */
        @Nullable
        public Long getUnattendedIntervalMs() {
            return unattendedIntervalMs;
        }

        /** {@link #unattendedIntervalMs} with the {@value #DEFAULT_UNATTENDED_INTERVAL_MS}ms reader default (a non-positive authored value reads as the default too). */
        public long effectiveUnattendedIntervalMs() {
            return unattendedIntervalMs != null && unattendedIntervalMs > 0
                    ? unattendedIntervalMs : DEFAULT_UNATTENDED_INTERVAL_MS;
        }

        /** The owner ceiling on how many accrued unattended cycles ONE gather pays, or null when none is set. */
        @Nullable
        public Integer getMaxUnattendedGatherCycles() {
            return maxUnattendedGatherCycles;
        }

        /**
         * PURE, the min-of-caps gather ceiling: {@code actionMax} (the action's own {@code
         * Work.Unattended.MaxCycles}, already reader-defaulted) clamped by
         * {@link #maxUnattendedGatherCycles} when authored. A null or non-positive owner value
         * leaves {@code actionMax} alone - "no owner ceiling" has the same one spelling
         * {@link #atCapacity} gives the other limits.
         */
        public int clampGatherCycles(int actionMax) {
            return maxUnattendedGatherCycles != null && maxUnattendedGatherCycles > 0
                    ? Math.min(actionMax, maxUnattendedGatherCycles) : actionMax;
        }

        /**
         * The retired {@code MaxCustodyClaimsPerWorld} leaf's authored value, kept decoded ONLY so
         * the settings fold can warn once naming {@code MaxStashesPerSection}; nothing enforces it.
         */
        @Nullable
        public Integer getRetiredMaxCustodyClaimsPerWorld() {
            return retiredMaxCustodyClaimsPerWorld;
        }

        /**
         * PURE: is {@code max} an active ceiling that {@code currentCount} has already reached? The
         * ONE predicate all three limits are enforced through, so "unlimited" has exactly one
         * spelling (null, or a non-positive number an owner may have typed by mistake - a ceiling of
         * zero or less would otherwise mean "this feature is off", which is what the engine's own
         * Enabled switch is for).
         *
         * <p>{@code currentCount} is a SUPPLIER, not a number, so a caller never pays for counting
         * what a limit nobody set was going to ignore anyway - the unlimited default costs one null
         * check at each enforcement point.
         */
        public static boolean atCapacity(@Nullable Integer max, @Nonnull IntSupplier currentCount) {
            return max != null && max > 0 && currentCount.getAsInt() >= max;
        }
    }

    /**
     * The panel layout, lifetime and look for {@code ui.StationSummaryHud}. {@code Color} is this
     * panel's own tint over the look every HUD card shares (the shared library's
     * {@code Server/ZiggfreedCommon/HudCards/Default.json}): one hex multiplied over the frame,
     * eight digits carrying a transparency in the last two, absent meaning the shared look.
     */
    public static final class SummaryHud {
        @Nullable protected Boolean enabled;
        @Nullable protected String position;
        @Nullable protected Integer offsetX;
        @Nullable protected Integer offsetY;
        @Nullable protected Long ttlMs;
        @Nullable protected Integer maxRows;
        @Nullable protected String color;

        public static final BuilderCodec<SummaryHud> CODEC = BuilderCodec.builder(SummaryHud.class, SummaryHud::new)
                .appendInherited(new KeyedCodec<>("Enabled", Codec.BOOLEAN, false),
                        (o, v) -> o.enabled = v, o -> o.enabled, (o, p) -> o.enabled = p.enabled)
                .metadata(EditorSchema.defaultValue(true))
                .documentation("Whether the end-of-session summary panel shows at all; defaults to true.").add()
                .appendInherited(new KeyedCodec<>("Position", Codec.STRING, false),
                        (o, v) -> o.position = v, o -> o.position, (o, p) -> o.position = p.position)
                .documentation("A shared-library HudPosition preset id, authored PascalCase like every other id in this schema (e.g. 'TopCenter'); the legacy SCREAMING_SNAKE spelling ('TOP_CENTER') still resolves since matching is case- and underscore-insensitive. Null or unknown falls back to the HUD's own default.")
                .metadata(new UIEditor(new UIEditor.Dropdown("rpgstations:hud-positions"))).add()
                .appendInherited(new KeyedCodec<>("OffsetX", Codec.INTEGER, false),
                        (o, v) -> o.offsetX = v, o -> o.offsetX, (o, p) -> o.offsetX = p.offsetX)
                .documentation("Horizontal pixel offset from the chosen Position preset; defaults to 0.").add()
                .appendInherited(new KeyedCodec<>("OffsetY", Codec.INTEGER, false),
                        (o, v) -> o.offsetY = v, o -> o.offsetY, (o, p) -> o.offsetY = p.offsetY)
                .documentation("Vertical pixel offset from the chosen Position preset.").add()
                .appendInherited(new KeyedCodec<>("TtlMs", Codec.LONG, false),
                        (o, v) -> o.ttlMs = v, o -> o.ttlMs, (o, p) -> o.ttlMs = p.ttlMs)
                .documentation("How long the summary panel stays on screen, in milliseconds. A run "
                        + "that ended by itself, with its worker still standing at the station, keeps its "
                        + "panel up until they step away, and this is how long it lingers from that moment.")
                .addValidator(CodecWarnValidators.positive("SummaryHud.TtlMs should be positive.")).add()
                .appendInherited(new KeyedCodec<>("MaxRows", Codec.INTEGER, false),
                        (o, v) -> o.maxRows = v, o -> o.maxRows, (o, p) -> o.maxRows = p.maxRows)
                .documentation("How many ledger rows the panel may grow to before the rest fold into "
                        + "a single '+N more' line. The panel sizes itself to whatever is showing, so "
                        + "a quiet session still draws a short panel and this is only the ceiling a "
                        + "busy one stops at; lower it to keep the panel small on a crowded screen. "
                        + "The panel has a hard ceiling of its own that a larger number cannot pass, "
                        + "and leaving this out uses it.")
                .addValidator(CodecWarnValidators.positive("SummaryHud.MaxRows should be positive.")).add()
                .appendInherited(new KeyedCodec<>("Color", Codec.STRING, false),
                        (o, v) -> o.color = v, o -> o.color, (o, p) -> o.color = p.color)
                .documentation("The colour the summary panel's frame is drawn in, as a hex that "
                        + "MULTIPLIES the shipped frame: #ffffff is exactly the shipped look, a darker "
                        + "hex darkens it, a hue tints it, and eight digits carry a transparency in the "
                        + "last two (#ffffffb8 is about 72 percent). Left out, the panel takes the look "
                        + "every HUD card shares, Server/ZiggfreedCommon/HudCards/Default.json, so one "
                        + "file dims every card at once; state it here to treat this panel differently. "
                        + "A value that is not a #rrggbb or #rrggbbaa hex is ignored with one line in "
                        + "the log.").add()
                .build();

        @Nonnull
        public static SummaryHud of(@Nullable Boolean enabled, @Nullable String position,
                @Nullable Integer offsetY, @Nullable Long ttlMs) {
            return of(enabled, position, null, offsetY, ttlMs);
        }

        @Nonnull
        public static SummaryHud of(@Nullable Boolean enabled, @Nullable String position,
                @Nullable Integer offsetX, @Nullable Integer offsetY, @Nullable Long ttlMs) {
            SummaryHud h = new SummaryHud();
            h.enabled = enabled;
            h.position = position;
            h.offsetX = offsetX;
            h.offsetY = offsetY;
            h.ttlMs = ttlMs;
            return h;
        }

        public boolean isEnabled() {
            return enabled == null || enabled;
        }

        /** A {@code common.ui.hud.HudPosition}-preset id (e.g. {@code "TopCenter"}, SCREAMING_SNAKE alias accepted); null/unknown falls back to the HUD's own default. */
        @Nullable
        public String getPosition() {
            return position;
        }

        /** Horizontal pixel offset from the chosen {@link #position} preset; null = the HUD's own default. */
        @Nullable
        public Integer getOffsetX() {
            return offsetX;
        }

        @Nullable
        public Integer getOffsetY() {
            return offsetY;
        }

        @Nullable
        public Long getTtlMs() {
            return ttlMs;
        }

        /**
         * How many ledger rows the panel may grow to before the rest fold into one "+N more" line;
         * null (or a number nobody could draw) leaves the panel on its own ceiling. The panel is
         * what enforces it, since only the panel knows how many rows its own document declares.
         */
        @Nullable
        public Integer getMaxRows() {
            return maxRows == null || maxRows <= 0 ? null : maxRows;
        }

        /**
         * This panel's own frame colour as authored, trimmed, or null for none (the shared HUD card
         * look). The panel is what validates it, through the shared library's own hex reader, so a
         * value that is not a hex is ignored there with one line rather than refused here.
         */
        @Nullable
        public String getColor() {
            return color == null || color.isBlank() ? null : color.trim();
        }
    }
}
