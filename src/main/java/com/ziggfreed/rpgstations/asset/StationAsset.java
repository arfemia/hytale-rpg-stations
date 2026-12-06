package com.ziggfreed.rpgstations.asset;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.assetstore.AssetExtraInfo;
import com.hypixel.hytale.assetstore.codec.AssetBuilderCodec;
import com.hypixel.hytale.assetstore.map.DefaultAssetMap;
import com.hypixel.hytale.assetstore.map.JsonAssetWithMap;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.codecs.array.ArrayCodec;
import com.hypixel.hytale.codec.schema.metadata.ui.UIEditor;
import com.hypixel.hytale.codec.schema.metadata.ui.UIEditorSectionStart;

import java.util.LinkedHashMap;
import java.util.Map;
import com.ziggfreed.common.asset.EditorSchema;
import com.ziggfreed.common.factor.FactorFormula;
import com.ziggfreed.common.codec.InheritMapCodec;
import com.ziggfreed.common.codec.Vec3;
import com.ziggfreed.common.codec.TagMatch;

/**
 * An interactive work station (diegetic work loop), loaded from a pack's
 * {@code Server/RpgStations/Stations/*.json}.
 *
 * <p><b>A station is an ORDERED LIST OF SELF-CONTAINED ACTIONS.</b> Everything about HOW work runs
 * lives inside an {@link ActionDef} entry of {@link #actions}: its own recipe, tool gate, work
 * cadence, custody, worker presentation, and moments. This asset itself keeps only the four things
 * that genuinely belong to the STATION rather than to a job:
 * <ul>
 *   <li>{@link #identity} - the station IS one thing (name, description, icon).</li>
 *   <li>{@link #block} - one worker per placed block is a property of the block.</li>
 *   <li>{@link #requires} - may you use this station AT ALL. It is ANDed with the engaged action's
 *   own {@code Requires}; it never supplies a default for one.</li>
 *   <li>{@link #flairs} - a cosmetic lookup table keyed by moment id, consulted by every action.</li>
 * </ul>
 * No group here is a per-action default: an action reads its own groups, or the {@code Ref}/native
 * {@code Parent} base it explicitly names, and nothing else. Truly shared pieces are separate
 * {@link ActionAsset} files referenced by id.
 *
 * <p><b>Pattern A - full structured asset, the runtime authority.</b> {@link #CODEC} is the
 * single decode schema for this type; every decoded instance folds into
 * {@code StationCatalog} (defaults &lt; pack). Every top-level field, and every leaf of every
 * nested group codec, is registered via {@code appendInherited} (never plain {@code append}),
 * so native {@code Parent} partial-overlay works.
 */
public final class StationAsset
        implements JsonAssetWithMap<String, DefaultAssetMap<String, StationAsset>> {

    private String id;
    private AssetExtraInfo.Data data;

    @Nullable private Identity identity;
    /** Properties of the PLACED BLOCK itself (occupancy), never of a job run at it. */
    @Nullable private Block block;
    /**
     * The station-entry gate, ANDed with the engaged action's own {@code Requires} at engage.
     * Deliberately not a default: an action that authors none is gated by this one alone.
     */
    @Nullable private Requires requires;
    /** Named cosmetic flair overrides, keyed by flair id. */
    @Nullable private Map<String, Flair> flairs;
    /**
     * The station's actions, in AUTHORED ORDER - which IS selection priority (the first entry whose
     * {@code Select} matches the context wins). Every station authors at least one; an empty/absent
     * array leaves the station inert (the validator reports it).
     */
    @Nullable private ActionDef[] actions;

    public static final AssetBuilderCodec<String, StationAsset> CODEC = AssetBuilderCodec.builder(
                    StationAsset.class,
                    StationAsset::new,
                    Codec.STRING,
                    // CANONICALIZE the id to lowercase AT DECODE: the engine's asset key is the
                    // verbatim PascalCase FILENAME, while every consumer (lang keys, the catalog
                    // map, the interaction's Station param) is authored lowercase.
                    (a, id) -> a.id = id == null ? null : id.toLowerCase(java.util.Locale.ROOT),
                    a -> a.id,
                    (a, extra) -> a.data = extra,
                    a -> a.data)
            .append(new KeyedCodec<>("Name", Codec.STRING, false),
                    (a, name) -> { /* no-op - id already comes from the filename */ },
                    a -> a.id)
            .documentation("Ignored - the station id comes from the asset filename, not this key. Kept as a schema field for editor display only.").add()
            .appendInherited(new KeyedCodec<>("Identity", Identity.CODEC, false),
                    (a, v) -> a.identity = v, a -> a.identity, (a, parent) -> a.identity = parent.identity)
            .documentation("Display name/description localization keys plus the icon item id, shown at the station's engage prompt and any station-listing UI.")
            .metadata(new UIEditorSectionStart("Identity")).add()
            .appendInherited(new KeyedCodec<>("Block", Block.CODEC, false),
                    (a, v) -> a.block = v, a -> a.block, (a, parent) -> a.block = parent.block)
            .documentation("Properties of the PLACED BLOCK: currently just Exclusive, whether one worker at a time owns it.")
            .metadata(new UIEditorSectionStart("Block")).add()
            .appendInherited(new KeyedCodec<>("Requires", Requires.CODEC, false),
                    (a, v) -> a.requires = v, a -> a.requires, (a, parent) -> a.requires = parent.requires)
            .documentation("The STATION-entry gate, the shared Requires block (Factors, Permission, Quests, Custom, AllOf, AnyOf, Not; Conditions reads as Factors), evaluated once at engage and ANDed with the engaged action's own Requires. It never supplies a default for an action. A refused player is told what is missing.")
            .metadata(new UIEditorSectionStart("Requires")).add()
            .appendInherited(new KeyedCodec<>("Flairs",
                            new InheritMapCodec<>(Flair.CODEC, LinkedHashMap::new), false),
                    (a, v) -> a.flairs = v, a -> a.flairs, (a, parent) -> a.flairs = parent.flairs)
            .documentation("Named cosmetic flair overrides, keyed by flair id; each entry overlays its non-null Moments onto the base presentation when that flair is unlocked for the player. Under native Parent the map merges PER FLAIR ID, so a child restyling one flair inherits every other flair the base authored.")
            .metadata(new UIEditorSectionStart("Flairs")).add()
            .appendInherited(new KeyedCodec<>("Actions",
                            new ArrayCodec<>(ActionDef.CODEC, ActionDef[]::new), false),
                    (a, v) -> a.actions = v, a -> a.actions, (a, parent) -> a.actions = parent.actions)
            .documentation("This station's actions, in AUTHORED ORDER - the order IS selection priority, so the first entry whose Select matches the held or placed material runs. Each entry is self-contained; nothing is inherited from the station.")
            .metadata(new UIEditorSectionStart("Actions")).add()
            .build();

    public StationAsset() {
    }

    /** Java-side construction path; sets the same fields the codec fills. */
    @Nonnull
    public static StationAsset of(@Nonnull String id, @Nullable Identity identity) {
        StationAsset a = new StationAsset();
        a.id = id;
        a.identity = identity;
        return a;
    }

    /** Java-side construction path with the station's ordered action list. */
    @Nonnull
    public static StationAsset of(@Nonnull String id, @Nullable Identity identity,
            @Nullable ActionDef... actions) {
        StationAsset a = of(id, identity);
        a.actions = actions;
        return a;
    }

    /** The CANONICAL lowercase station id, normalized at decode from the engine's PascalCase filename key. */
    @Override
    public String getId() {
        return id;
    }

    /**
     * The PascalCase, underscore-preserving filename a station id decodes to (the CODEC's
     * {@code toLowerCase} transform run backwards). Used by tests to locate a shipped
     * {@code Server/RpgStations/Stations/<Name>.json} by id.
     */
    @Nonnull
    public static String filenameFor(@Nonnull String id) {
        String[] parts = id.split("_");
        StringBuilder sb = new StringBuilder(id.length());
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append('_');
            }
            String part = parts[i];
            if (part.isEmpty()) {
                continue;
            }
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1));
            }
        }
        return sb.toString();
    }

    @Nullable
    public Identity getIdentity() {
        return identity;
    }

    /** Placed-block properties (occupancy); null = the reader defaults (exclusive). */
    @Nullable
    public Block getBlock() {
        return block;
    }

    /** The STATION-entry gate, ANDed with the engaged action's own; null = no station gate. */
    @Nullable
    public Requires getRequires() {
        return requires;
    }

    /** Named cosmetic flair overrides, keyed by flair id; null = none authored. */
    @Nullable
    public Map<String, Flair> getFlairs() {
        return flairs;
    }

    /**
     * This station's actions in AUTHORED ORDER (which IS selection priority); null/empty leaves the
     * station inert - see {@code station.ActionResolver}.
     */
    @Nullable
    public ActionDef[] getActions() {
        return actions;
    }

    /** Java-side test/fixture helper; not part of any codec fold. */
    @Nonnull
    public StationAsset withActions(@Nullable ActionDef... actions) {
        this.actions = actions;
        return this;
    }

    /** Java-side test/fixture helper; not part of any codec fold. */
    @Nonnull
    public StationAsset withBlock(@Nullable Block block) {
        this.block = block;
        return this;
    }

    /** Java-side test/fixture helper; not part of any codec fold. */
    @Nonnull
    public StationAsset withRequires(@Nullable Requires requires) {
        this.requires = requires;
        return this;
    }

    /** Java-side test/fixture helper; not part of any codec fold. */
    @Nonnull
    public StationAsset withFlairs(@Nullable Map<String, Flair> flairs) {
        this.flairs = flairs;
        return this;
    }

    // ==================== Nested groups (nullable leaves) ====================

    /**
     * The PLACED BLOCK's own properties - the one thing a station owns that is not a property of a
     * job. {@link #exclusive} reader-defaults to {@code true}: one worker at a time owns a placed
     * station block, so a second player's engage is denied while it is occupied.
     */
    public static final class Block {
        @Nullable protected Boolean exclusive;

        public static final BuilderCodec<Block> CODEC = BuilderCodec.builder(Block.class, Block::new)
                .appendInherited(new KeyedCodec<>("Exclusive", Codec.BOOLEAN, false),
                        (o, v) -> o.exclusive = v, o -> o.exclusive, (o, p) -> o.exclusive = p.exclusive)
                .documentation("Whether one worker at a time owns this placed block (a second player's engage is denied while it is occupied). Reader-defaults to true.").add()
                .build();

        @Nonnull
        public static Block of(@Nullable Boolean exclusive) {
            Block b = new Block();
            b.exclusive = exclusive;
            return b;
        }

        @Nullable
        public Boolean getExclusive() {
            return exclusive;
        }

        /** {@link #exclusive}, reader-defaulted to {@code true} when absent. */
        public boolean effectiveExclusive() {
            return exclusive == null || exclusive;
        }

        /** The reader default for a station that authors no {@code Block} group at all. */
        public static boolean effectiveExclusive(@Nullable Block block) {
            return block == null || block.effectiveExclusive();
        }
    }

    /** Display keys and icon (an item id, per the ability-icon convention). */
    public static final class Identity {
        @Nullable protected String nameKey;
        @Nullable protected String descKey;
        @Nullable protected String icon;

        public static final BuilderCodec<Identity> CODEC = BuilderCodec.builder(Identity.class, Identity::new)
                .appendInherited(new KeyedCodec<>("NameKey", Codec.STRING, false),
                        (o, v) -> o.nameKey = v, o -> o.nameKey, (o, p) -> o.nameKey = p.nameKey)
                .documentation("The localization key resolved client-side for the station's display name; null = no name shown.")
                .metadata(new UIEditor(new UIEditor.LocalizationKeyField("rpgstations.station.{assetId}.name", true))).add()
                .appendInherited(new KeyedCodec<>("DescKey", Codec.STRING, false),
                        (o, v) -> o.descKey = v, o -> o.descKey, (o, p) -> o.descKey = p.descKey)
                .documentation("The localization key resolved client-side for the station's description; null = no description shown.")
                .metadata(new UIEditor(new UIEditor.LocalizationKeyField("rpgstations.station.{assetId}.desc"))).add()
                .appendInherited(new KeyedCodec<>("Icon", Codec.STRING, false),
                        (o, v) -> o.icon = v, o -> o.icon, (o, p) -> o.icon = p.icon)
                .documentation("An item id whose icon represents this station in any station-listing UI (the ability-icon convention).")
                .metadata(new UIEditor(new UIEditor.Icon("{assetId}", 64, 64))).add()
                .build();

        @Nonnull
        public static Identity of(@Nullable String nameKey, @Nullable String descKey, @Nullable String icon) {
            Identity i = new Identity();
            i.nameKey = nameKey;
            i.descKey = descKey;
            i.icon = icon;
            return i;
        }

        @Nullable
        public String getNameKey() {
            return nameKey;
        }

        @Nullable
        public String getDescKey() {
            return descKey;
        }

        @Nullable
        public String getIcon() {
            return icon;
        }
    }

    /**
     * The work-loop cadence and bounds. Reader defaults ({@code StationService}):
     * {@code CycleMs} 5000, {@code MaxDurationMs} 600000, {@code MaxMoveMeters} 0.5.
     * {@code MaxMoveMeters} is an EXIT trigger, NOT an anti-idle guard. Block occupancy is NOT here:
     * one worker per placed block is a property of the block ({@link Block#getExclusive()}).
     */
    public static final class Work {
        @Nullable protected Long cycleMs;
        @Nullable protected Long maxDurationMs;
        @Nullable protected Double maxMoveMeters;
        @Nullable protected Contribution[] perCycleContributions;
        @Nullable protected Idle idle;
        @Nullable protected Boolean looping;
        @Nullable protected Boolean queue;
        @Nullable protected Unattended unattended;
        @Nullable protected Carry carry;
        @Nullable protected Overflow overflow;
        @Nullable protected LoadAll loadAll;
        @Nullable protected Heap heap;
        @Nullable protected Intake intake;

        public static final BuilderCodec<Work> CODEC = BuilderCodec.builder(Work.class, Work::new)
                .appendInherited(new KeyedCodec<>("CycleMs", Codec.LONG, false),
                        (o, v) -> o.cycleMs = v, o -> o.cycleMs, (o, p) -> o.cycleMs = p.cycleMs)
                .documentation("Milliseconds per work cycle (one Convert transaction / one implicit-program run). Reader-defaults to 5000.")
                .addValidator(CodecWarnValidators.positive("Work.CycleMs should be positive; a station with a zero/negative cycle time may spin the work loop uncontrollably.")).add()
                .appendInherited(new KeyedCodec<>("MaxDurationMs", Codec.LONG, false),
                        (o, v) -> o.maxDurationMs = v, o -> o.maxDurationMs,
                        (o, p) -> o.maxDurationMs = p.maxDurationMs)
                .documentation("The hard session-duration cap in milliseconds; the heartbeat stops the session once elapsed. Reader-defaults to 600000 (10 minutes).")
                .addValidator(CodecWarnValidators.positive("Work.MaxDurationMs should be positive.")).add()
                .appendInherited(new KeyedCodec<>("MaxMoveMeters", Codec.DOUBLE, false),
                        (o, v) -> o.maxMoveMeters = v, o -> o.maxMoveMeters,
                        (o, p) -> o.maxMoveMeters = p.maxMoveMeters)
                .documentation("The walk-off EXIT trigger radius in meters from the engage position (not an anti-idle guard). Reader-defaults to 1.5.")
                .addValidator(CodecWarnValidators.positive("Work.MaxMoveMeters should be positive.")).add()
                .appendInherited(new KeyedCodec<>("PerCycleContributions",
                                new ArrayCodec<>(Contribution.CODEC, Contribution[]::new), false),
                        (o, v) -> o.perCycleContributions = v, o -> o.perCycleContributions,
                        (o, p) -> o.perCycleContributions = p.perCycleContributions)
                .documentation("Amounts posted on every completed cycle, forwarded verbatim on the cycle-completed "
                        + "event; the engine never interprets a channel itself. On an IDLE cycle each Amount is "
                        + "pre-scaled by Work.Idle.Fraction. Contrast Roll.Grants.Contributions, which is one-shot "
                        + "and never scaled.").add()
                .appendInherited(new KeyedCodec<>("Idle", Idle.CODEC, false),
                        (o, v) -> o.idle = v, o -> o.idle, (o, p) -> o.idle = p.idle)
                .documentation("Opt-in no-material idle practice mode: authoring this group at all turns it on; absent = off (a NO_INPUTS start is denied).").add()
                .appendInherited(new KeyedCodec<>("Looping", Codec.BOOLEAN, false),
                        (o, v) -> o.looping = v, o -> o.looping, (o, p) -> o.looping = p.looping)
                .metadata(EditorSchema.defaultValue(true))
                .documentation("Does the program (implicit or authored Steps) re-run every CycleMs? Default true (the classic loop); false completes the whole session after one run (the ritual shape).").add()
                .appendInherited(new KeyedCodec<>("Queue", Codec.BOOLEAN, false),
                        (o, v) -> o.queue = v, o -> o.queue, (o, p) -> o.queue = p.queue)
                .metadata(EditorSchema.defaultValue(false))
                .documentation("Run the authored Steps program once per FILLED custody socket, in authored socket order, each run working that one socket's piece (it is the piece the factors read and the piece the Convert phase consumes) until every socket is empty. Default false. Meant for a Looping false ritual over several single-item sockets; a one-socket station is unaffected.").add()
                .appendInherited(new KeyedCodec<>("Unattended", Unattended.CODEC, false),
                        (o, v) -> o.unattended = v, o -> o.unattended, (o, p) -> o.unattended = p.unattended)
                .documentation("Opt-in unattended processing over placed custody: authoring this group at all turns it on (absent = attended-only). While nobody works the station, its recipe conversions keep settling against the placed piles on world game time - the transform happens immediately, and the loot rolls and contribution posts it would have earned accrue on the output pile and pay out to whoever gathers it.")
                .metadata(new UIEditorSectionStart("Unattended")).add()
                .appendInherited(new KeyedCodec<>("Carry", Carry.CODEC, false),
                        (o, v) -> o.carry = v, o -> o.carry, (o, p) -> o.carry = p.carry)
                .documentation("Opt-in carry of the work's count across a short break: a session a worker starts at this station and action within Carry.Within seconds of their last one there ending starts its cycle count where that one stopped, so whatever reads the cycle count (rpgstations:cycle_count, a ZigWorkingAt CyclesMin) carries on. The session's own length, cap and summary still count from zero. Absent: every session counts from its first cycle.")
                .add()
                .appendInherited(new KeyedCodec<>("Overflow", Overflow.CODEC, false),
                        (o, v) -> o.overflow = v, o -> o.overflow, (o, p) -> o.overflow = p.overflow)
                .documentation("Opt-in overflow chests: while a worker's session runs, whatever a pass cannot fit in their bag (output, a find, a returned piece) first goes into the chests within Overflow.Within blocks of the station, nearest first, and only what those cannot take drops at the station as ever. Absent: the ground at the station.")
                .add()
                .appendInherited(new KeyedCodec<>("LoadAll", LoadAll.CODEC, false),
                        (o, v) -> o.loadAll = v, o -> o.loadAll, (o, p) -> o.loadAll = p.loadAll)
                .documentation("Opt-in load-all press: a crouched press that places a piece goes on placing every further piece from the presser's bag that a socket accepts, one press each as a plain press would, while the custody has room, taking only pieces of a quality value at or under LoadAll.QualityMax. Absent: a press places one stack.")
                .add()
                .appendInherited(new KeyedCodec<>("Heap", Heap.CODEC, false),
                        (o, v) -> o.heap = v, o -> o.heap, (o, p) -> o.heap = p.heap)
                .documentation("Opt-in heap: a worker whose Heap.Max reads two or more may keep several pieces of ONE item in a single-item socket, each as its own real stack (wear and stamps travel with it), and one Convert beat then converts every piece of the heap at once, one conversion per piece with their returns added together. A piece beyond the first must be the very item already there and at or under Heap.QualityMax. Absent: a single-item socket holds one piece.")
                .add()
                .appendInherited(new KeyedCodec<>("Intake", Intake.CODEC, false),
                        (o, v) -> o.intake = v, o -> o.intake, (o, p) -> o.intake = p.intake)
                .documentation("Opt-in intake: a block a worker breaks anywhere within Intake.Within blocks of one of their own loaded piles at this action, whose drops the pile takes, hands those drops into the nearest such pile that has room instead of dropping them (what the pile cannot take drops as ever). With Intake.Link the worker's linked pile here takes them first, from anywhere in the same world, loaded or not. Absent: a broken block drops where it stood.")
                .add()
                .build();

        /**
         * The load-all press ({@code Work.LoadAll}): {@code QualityMax}, a per-presser formula read at the press, is the
         * highest item quality value (the {@code hytale:item_quality} reading: the game's Common 1, Uncommon 2) a further
         * piece may carry; 0 or less loads nothing more.
         */
        public static final class LoadAll {
            @Nullable protected FactorFormula qualityMax;

            public static final BuilderCodec<LoadAll> CODEC = BuilderCodec.builder(LoadAll.class, LoadAll::new)
                    .appendInherited(new KeyedCodec<>("QualityMax", FactorFormula.codec(AssetEditorDataSets.FACTORS), false),
                            (o, v) -> o.qualityMax = v, o -> o.qualityMax, (o, p) -> o.qualityMax = p.qualityMax)
                    .documentation("The highest quality value (Common 1, Uncommon 2, Rare 3) a further piece a crouched press loads may carry, a formula read for the presser (Base plus weighted Factors, held in its Clamp and rounded); 0 or less loads nothing more. Absent: none.")
                    .add()
                    .build();

            @Nonnull
            public static LoadAll of(@Nullable FactorFormula qualityMax) {
                LoadAll l = new LoadAll();
                l.qualityMax = qualityMax;
                return l;
            }

            @Nullable
            public FactorFormula getQualityMax() {
                return qualityMax == null || qualityMax.isEmpty() ? null : qualityMax;
            }
        }

        /**
         * The heap ({@code Work.Heap}): {@code Max}, how many pieces of one item a single-item socket holds at most for
         * the worker (the first included; 1 or less heaps nothing), and {@code QualityMax}, the highest item quality value
         * a further piece may carry, both per-worker formulas read at the press.
         */
        public static final class Heap {
            @Nullable protected FactorFormula max;
            @Nullable protected FactorFormula qualityMax;

            public static final BuilderCodec<Heap> CODEC = BuilderCodec.builder(Heap.class, Heap::new)
                    .appendInherited(new KeyedCodec<>("Max", FactorFormula.codec(AssetEditorDataSets.FACTORS), false),
                            (o, v) -> o.max = v, o -> o.max, (o, p) -> o.max = p.max)
                    .documentation("How many pieces of one item a single-item socket holds at most for the worker, the first included, a formula read at each press (Base plus weighted Factors, held in its Clamp and rounded); 1 or less heaps nothing. Absent: no heap.")
                    .add()
                    .appendInherited(new KeyedCodec<>("QualityMax", FactorFormula.codec(AssetEditorDataSets.FACTORS), false),
                            (o, v) -> o.qualityMax = v, o -> o.qualityMax, (o, p) -> o.qualityMax = p.qualityMax)
                    .documentation("The highest quality value (Common 1, Uncommon 2, Rare 3) a further piece may carry to join a heap, a formula read for the worker at the press (Base plus weighted Factors, held in its Clamp and rounded). A piece whose quality cannot be read never joins. Absent: any quality.")
                    .add()
                    .build();

            @Nonnull
            public static Heap of(@Nullable FactorFormula max, @Nullable FactorFormula qualityMax) {
                Heap h = new Heap();
                h.max = max;
                h.qualityMax = qualityMax;
                return h;
            }

            @Nullable
            public FactorFormula getMax() {
                return max == null || max.isEmpty() ? null : max;
            }

            @Nullable
            public FactorFormula getQualityMax() {
                return qualityMax == null || qualityMax.isEmpty() ? null : qualityMax;
            }
        }

        @Nullable
        public Heap getHeap() {
            return heap;
        }

        /** A copy of this group carrying {@code heap} in place of its own, every other leaf shared. */
        @Nonnull
        public Work copyWithHeap(@Nullable Heap heap) {
            Work w = copyWithUnattended(unattended);
            w.heap = heap;
            return w;
        }

        /**
         * The intake ({@code Work.Intake}): {@code Within}, a per-worker formula read at the break, is how many blocks
         * from the worker a loaded pile of theirs at this action may stand to take the drops of a block they break; 0
         * or less, none. {@code Link}, read for the loader when they load a pile by hand and for the breaker at the
         * break, links the worker to the last pile they loaded here (saved with them) and sends what they break to it
         * at any distance in the same world, loaded or not: an unloaded pile's share waits in the world's saved intake
         * queue, at most {@code Waits} items a pile, until its chunk loads.
         */
        public static final class Intake {
            @Nullable protected FactorFormula within;
            @Nullable protected FactorFormula link;
            @Nullable protected FactorFormula waits;

            public static final BuilderCodec<Intake> CODEC = BuilderCodec.builder(Intake.class, Intake::new)
                    .appendInherited(new KeyedCodec<>("Within", FactorFormula.codec(AssetEditorDataSets.FACTORS), false),
                            (o, v) -> o.within = v, o -> o.within, (o, p) -> o.within = p.within)
                    .documentation("Blocks from the worker that a loaded pile of theirs at this action may stand to take the drops of a block they break, a formula read for the worker at the break (Base plus weighted Factors, held in its Clamp and rounded, at most 64); 0 or less takes none. Absent: none.")
                    .add()
                    .appendInherited(new KeyedCodec<>("Link", FactorFormula.codec(AssetEditorDataSets.FACTORS), false),
                            (o, v) -> o.link = v, o -> o.link, (o, p) -> o.link = p.link)
                    .documentation("Whether the worker's link reaches this action, a formula read for the worker (Base plus weighted Factors, held in its Clamp and rounded): 1 or more and the last pile they load here by hand becomes their linked pile, saved with them and told at the pile, and what they break that it takes goes into it from anywhere in the same world, before any pile Within reaches; a linked pile whose chunk is not loaded keeps it waiting in the world's saved intake queue until the chunk loads. Loading another such pile moves the link; the station broken or taken over ends it. A linked station that runs empty stays linked: what the worker breaks next that it takes starts a new load in it, as a hand load does, once the worker is in that world. 0 or less: no link. Absent: none.")
                    .add()
                    .appendInherited(new KeyedCodec<>("Waits", FactorFormula.codec(AssetEditorDataSets.FACTORS), false),
                            (o, v) -> o.waits = v, o -> o.waits, (o, p) -> o.waits = p.waits)
                    .documentation("How many items may wait at most for one linked pile of this action while its chunk is not loaded, a formula read for the breaker at the break (Base plus weighted Factors, held in its Clamp and rounded), never past what the custody holds (Custody.MaxQuantity); what would go past it drops as a plain break's would. 0 or less: nothing waits, so a linked pile takes only while it is loaded. Absent: nothing waits.")
                    .add()
                    .build();

            @Nonnull
            public static Intake of(@Nullable FactorFormula within) {
                return of(within, null, null);
            }

            @Nonnull
            public static Intake of(@Nullable FactorFormula within, @Nullable FactorFormula link,
                    @Nullable FactorFormula waits) {
                Intake i = new Intake();
                i.within = within;
                i.link = link;
                i.waits = waits;
                return i;
            }

            @Nullable
            public FactorFormula getWithin() {
                return within == null || within.isEmpty() ? null : within;
            }

            @Nullable
            public FactorFormula getLink() {
                return link == null || link.isEmpty() ? null : link;
            }

            @Nullable
            public FactorFormula getWaits() {
                return waits == null || waits.isEmpty() ? null : waits;
            }
        }

        @Nullable
        public Intake getIntake() {
            return intake;
        }

        /** A copy of this group carrying {@code intake} in place of its own, every other leaf shared. */
        @Nonnull
        public Work copyWithIntake(@Nullable Intake intake) {
            Work w = copyWithUnattended(unattended);
            w.intake = intake;
            return w;
        }

        @Nullable
        public LoadAll getLoadAll() {
            return loadAll;
        }

        /** A copy of this group carrying {@code loadAll} in place of its own, every other leaf shared. */
        @Nonnull
        public Work copyWithLoadAll(@Nullable LoadAll loadAll) {
            Work w = copyWithUnattended(unattended);
            w.loadAll = loadAll;
            return w;
        }

        /**
         * Overflow chests ({@code Work.Overflow}): {@code Within}, a per-worker formula read at engage, is how many
         * blocks from the station (in each axis) a chest takes what the worker's bag cannot; 0 or less, none.
         */
        public static final class Overflow {
            @Nullable protected FactorFormula within;

            public static final BuilderCodec<Overflow> CODEC = BuilderCodec.builder(Overflow.class, Overflow::new)
                    .appendInherited(new KeyedCodec<>("Within", FactorFormula.codec(AssetEditorDataSets.FACTORS), false),
                            (o, v) -> o.within = v, o -> o.within, (o, p) -> o.within = p.within)
                    .documentation("Blocks from the station, in each axis, that a chest may stand to take the overflow, a formula read for the worker at engage (Base plus weighted Factors, held in its Clamp and rounded); 0 or less takes none. Absent: none.")
                    .add()
                    .build();

            @Nonnull
            public static Overflow of(@Nullable FactorFormula within) {
                Overflow o = new Overflow();
                o.within = within;
                return o;
            }

            @Nullable
            public FactorFormula getWithin() {
                return within == null || within.isEmpty() ? null : within;
            }
        }

        @Nullable
        public Overflow getOverflow() {
            return overflow;
        }

        /** A copy of this group carrying {@code overflow} in place of its own, every other leaf shared. */
        @Nonnull
        public Work copyWithOverflow(@Nullable Overflow overflow) {
            Work w = copyWithUnattended(unattended);
            w.overflow = overflow;
            return w;
        }

        /**
         * The carry of a session's cycle count across a short break ({@code Work.Carry}): {@code Within}, a per-worker
         * formula read at engage, is how many seconds after the worker's last session at the same station and action
         * ended a new one still carries its count; 0 or less carries nothing. A count formula, so an extension can key
         * it on a worker's reading (a technique's rank).
         */
        public static final class Carry {
            @Nullable protected FactorFormula within;

            public static final BuilderCodec<Carry> CODEC = BuilderCodec.builder(Carry.class, Carry::new)
                    .appendInherited(new KeyedCodec<>("Within", FactorFormula.codec(AssetEditorDataSets.FACTORS), false),
                            (o, v) -> o.within = v, o -> o.within, (o, p) -> o.within = p.within)
                    .documentation("Seconds after the worker's last session here ended that a new one still carries its cycle count, a formula read for the worker at engage (Base plus weighted Factors, held in its Clamp and rounded); 0 or less carries nothing. Absent: nothing carries.")
                    .add()
                    .build();

            @Nonnull
            public static Carry of(@Nullable FactorFormula within) {
                Carry c = new Carry();
                c.within = within;
                return c;
            }

            @Nullable
            public FactorFormula getWithin() {
                return within == null || within.isEmpty() ? null : within;
            }
        }

        @Nullable
        public Carry getCarry() {
            return carry;
        }

        /** A copy of this group carrying {@code carry} in place of its own, every other leaf shared (an overlay's shape). */
        @Nonnull
        public Work copyWithCarry(@Nullable Carry carry) {
            Work w = copyWithUnattended(unattended);
            w.carry = carry;
            return w;
        }

        @Nonnull
        public static Work of(@Nullable Long cycleMs, @Nullable Long maxDurationMs,
                @Nullable Double maxMoveMeters, @Nullable Contribution[] perCycleContributions) {
            return of(cycleMs, maxDurationMs, maxMoveMeters, perCycleContributions, null);
        }

        @Nonnull
        public static Work of(@Nullable Long cycleMs, @Nullable Long maxDurationMs,
                @Nullable Double maxMoveMeters,
                @Nullable Contribution[] perCycleContributions, @Nullable Idle idle) {
            Work w = new Work();
            w.cycleMs = cycleMs;
            w.maxDurationMs = maxDurationMs;
            w.maxMoveMeters = maxMoveMeters;
            w.perCycleContributions = perCycleContributions;
            w.idle = idle;
            return w;
        }

        /** Java-side test/fixture helper for the looping flag; not part of any codec fold. */
        @Nonnull
        public Work withLooping(@Nullable Boolean looping) {
            this.looping = looping;
            return this;
        }

        /** Java-side test/fixture helper for the unattended group; not part of any codec fold. */
        @Nonnull
        public Work withUnattended(@Nullable Unattended unattended) {
            this.unattended = unattended;
            return this;
        }

        /** Java-side test/fixture helper for the queue flag; not part of any codec fold. */
        @Nonnull
        public Work withQueue(@Nullable Boolean queue) {
            this.queue = queue;
            return this;
        }

        /**
         * A copy of this group carrying {@code unattended} in place of its own, every other leaf shared: the shape
         * an extension's per-leaf {@code Work} overlay builds, never a write to the decoded asset.
         */
        @Nonnull
        public Work copyWithUnattended(@Nullable Unattended unattended) {
            Work w = of(cycleMs, maxDurationMs, maxMoveMeters, perCycleContributions, idle);
            w.looping = looping;
            w.queue = queue;
            w.unattended = unattended;
            w.carry = carry;
            w.overflow = overflow;
            w.loadAll = loadAll;
            w.heap = heap;
            w.intake = intake;
            return w;
        }

        @Nullable
        public Long getCycleMs() {
            return cycleMs;
        }

        @Nullable
        public Long getMaxDurationMs() {
            return maxDurationMs;
        }

        @Nullable
        public Double getMaxMoveMeters() {
            return maxMoveMeters;
        }

        /**
         * The per-cycle {@link Contribution} entries, posted on EVERY completed cycle and SCALED
         * (tool multiplier, plus the idle fraction on an idle cycle) - see {@link Contribution}'s
         * own javadoc for the site-fixed scaling contract.
         */
        @Nullable
        public Contribution[] getPerCycleContributions() {
            return perCycleContributions;
        }

        @Nullable
        public Idle getIdle() {
            return idle;
        }

        /**
         * Whether the program (implicit or authored {@code Steps}) re-runs per {@link #cycleMs}
         * cadence (design section 9.3 - {@code true}, the default when null, is "the classic
         * loop"), or a single completed program run completes the whole SESSION ({@code false} -
         * the ritual shape, e.g. the anvil's Enhance action). Read by
         * {@code station.step.StationStepKernel}'s program-completion handling, never by the pure
         * step engine itself.
         *
         * <p>Named {@code Looping} (the native boolean spelling for "this repeats forever") rather
         * than {@code Repeat}, which the engine reserves for an iteration COUNT - the meaning
         * {@code StationStep.Repeat} carries one nesting level down.
         */
        @Nullable
        public Boolean getLooping() {
            return looping;
        }

        /** {@link #looping}, reader-defaulted to {@code true} (the classic loop) when null. */
        public boolean effectiveLooping() {
            return looping == null || looping;
        }

        /**
         * The ritual QUEUE knob: after a completed program pass, the next filled custody socket (in
         * authored order) gets its own pass, until none is left. Orthogonal to {@link #looping}:
         * the queue decides whether ANOTHER piece is waiting, looping decides what happens once
         * nothing is. Null = off.
         */
        @Nullable
        public Boolean getQueue() {
            return queue;
        }

        /** {@link #queue}, reader-defaulted to {@code false} when null. */
        public boolean effectiveQueue() {
            return queue != null && queue;
        }

        /** The unattended-processing opt-in group, or {@code null} when the action is attended-only. */
        @Nullable
        public Unattended getUnattended() {
            return unattended;
        }

        /**
         * Opt-in no-material idle practice: when the station has no runnable conversion, the session
         * keeps cycling and forwards a small FRACTION of the authored per-cycle contributions instead
         * of stopping (no conversion, no loot). AUTHORING THIS GROUP AT ALL OPTS IN - {@link #enabled}
         * reader-defaults to {@code true}, the same group-presence-means-on idiom every other
         * nullable group with an {@code Enabled} leaf uses, so {@code "Idle": {"Fraction": 0.2}} does
         * what it looks like it does. The leaf survives purely so native {@code Parent} inheritance
         * can flip idle OFF on a child station while inheriting the rest of the group unchanged.
         * {@link #cycleMs} reader-defaults to 3x the effective {@code Work.CycleMs}, floored
         * at 2x it; {@link #fraction} reader-defaults to 0.1, clamped to {@code [0, 1]}.
         */
        public static final class Idle {
            @Nullable protected Boolean enabled;
            @Nullable protected Long cycleMs;
            @Nullable protected Double fraction;

            public static final BuilderCodec<Idle> CODEC = BuilderCodec.builder(Idle.class, Idle::new)
                    .appendInherited(new KeyedCodec<>("Enabled", Codec.BOOLEAN, false),
                            (o, v) -> o.enabled = v, o -> o.enabled, (o, p) -> o.enabled = p.enabled)
                    .documentation("Whether no-material idle practice applies when no conversion is runnable. Reader-defaults to TRUE when this group is authored; author false to inherit a Parent's Idle group with practice switched off.").add()
                    .appendInherited(new KeyedCodec<>("CycleMs", Codec.LONG, false),
                            (o, v) -> o.cycleMs = v, o -> o.cycleMs, (o, p) -> o.cycleMs = p.cycleMs)
                    .documentation("Milliseconds per idle cycle. Reader-defaults to 3x the effective Work.CycleMs, floored at 2x it.")
                    .addValidator(CodecWarnValidators.positive("Work.Idle.CycleMs should be positive.")).add()
                    .appendInherited(new KeyedCodec<>("Fraction", Codec.DOUBLE, false),
                            (o, v) -> o.fraction = v, o -> o.fraction, (o, p) -> o.fraction = p.fraction)
                    .documentation("The fraction of a normal cycle's Work.PerCycleContributions amounts an idle cycle "
                            + "posts (no conversion, no loot). Reader-defaults to 0.1, clamped to [0,1].")
                    .addValidator(CodecWarnValidators.nonNegative("Work.Idle.Fraction should not be negative.")).add()
                    .build();

            @Nonnull
            public static Idle of(@Nullable Boolean enabled, @Nullable Long cycleMs, @Nullable Double fraction) {
                Idle i = new Idle();
                i.enabled = enabled;
                i.cycleMs = cycleMs;
                i.fraction = fraction;
                return i;
            }

            @Nullable
            public Boolean getEnabled() {
                return enabled;
            }

            /** {@link #enabled}, reader-defaulted to {@code true} when null (an authored group means on). */
            public boolean effectiveEnabled() {
                return enabled == null || enabled;
            }

            @Nullable
            public Long getCycleMs() {
                return cycleMs;
            }

            /**
             * The fraction of a normal cycle's {@code Work.PerCycleContributions} amounts an idle
             * cycle posts; reader-defaulted to 0.1 and clamped to {@code [0, 1]} engine-side.
             */
            @Nullable
            public Double getFraction() {
                return fraction;
            }
        }

        /**
         * Opt-in unattended processing: AUTHORING THIS GROUP AT ALL OPTS IN ({@link #enabled}
         * reader-defaults to {@code true}, the same group-presence-means-on idiom {@link Idle}
         * uses; the leaf survives so a native {@code Parent} child can flip it off while
         * inheriting the rest). While no session works the station, the engine's throttled
         * unattended pass settles the action's recipe conversions against the block's PLACED
         * custody piles on WORLD GAME TIME (an outage settles nothing): inputs drain, outputs
         * land in their custody piles immediately, and the loot rolls plus contribution posts
         * those cycles would have earned ACCRUE on the output pile, paid out to whoever gathers
         * it - at the idle contribution rate ({@code Work.Idle.Fraction}), with every factor
         * resolved against the gatherer.
         *
         * <p>{@link #maxCycles} is ONE ceiling wearing both hats: the most cycles a single
         * catch-up settle may commit AND the most accrued cycles a single gather pays out.
         * Reader-defaults to {@value #DEFAULT_MAX_CYCLES} - at the default 5000ms cycle that
         * bounds a settle burst to about two minutes of work and keeps an overnight pot's payout
         * at a stack-scale number rather than thousands. {@link #catchUpMaxMs} caps how much
         * elapsed game time one settle may consume (reader default
         * {@value #DEFAULT_CATCH_UP_MAX_MS}ms = 24 hours, the native processing bench's own
         * catch-up ceiling); time beyond either ceiling is forfeited, never banked.
         */
        public static final class Unattended {

            /** The {@link #maxCycles} reader default: one settle burst, and one gather's payout, of at most this many cycles. */
            public static final int DEFAULT_MAX_CYCLES = 24;

            /** The {@link #catchUpMaxMs} reader default: 24 hours, the native processing bench's catch-up ceiling. */
            public static final long DEFAULT_CATCH_UP_MAX_MS = 86_400_000L;

            @Nullable protected Boolean enabled;
            @Nullable protected Integer maxCycles;
            @Nullable protected Long catchUpMaxMs;
            @Nullable protected Requires requires;
            @Nullable protected FactorFormula maxQuantity;
            @Nullable protected FactorFormula gatherMaxCycles;

            /** The one count-formula codec both per-player counts below share (this mod's factor pick list on each term). */
            private static final BuilderCodec<FactorFormula> COUNT_CODEC = FactorFormula.codec(AssetEditorDataSets.FACTORS);

            public static final BuilderCodec<Unattended> CODEC = BuilderCodec.builder(Unattended.class, Unattended::new)
                    .appendInherited(new KeyedCodec<>("Enabled", Codec.BOOLEAN, false),
                            (o, v) -> o.enabled = v, o -> o.enabled, (o, p) -> o.enabled = p.enabled)
                    .metadata(EditorSchema.defaultValue(true))
                    .documentation("Whether unattended settling applies. Reader-defaults to TRUE when this group is authored; author false to inherit a Parent's Unattended group with settling switched off.").add()
                    .appendInherited(new KeyedCodec<>("MaxCycles", Codec.INTEGER, false),
                            (o, v) -> o.maxCycles = v, o -> o.maxCycles, (o, p) -> o.maxCycles = p.maxCycles)
                    .documentation("One ceiling, both ends: the most cycles a single unattended settle may commit, and the most accrued cycles a single gather pays out. Reader-defaults to 24; time and accrual beyond it are forfeited, never banked.")
                    .addValidator(CodecWarnValidators.positive("Work.Unattended.MaxCycles should be positive.")).add()
                    .appendInherited(new KeyedCodec<>("CatchUpMaxMs", Codec.LONG, false),
                            (o, v) -> o.catchUpMaxMs = v, o -> o.catchUpMaxMs, (o, p) -> o.catchUpMaxMs = p.catchUpMaxMs)
                    .documentation("The most elapsed world game time one settle may consume, in milliseconds. Reader-defaults to 86400000 (24 hours); elapsed time beyond it is forfeited.")
                    .addValidator(CodecWarnValidators.positive("Work.Unattended.CatchUpMaxMs should be positive.")).add()
                    .appendInherited(new KeyedCodec<>("Requires", Requires.CODEC, false),
                            (o, v) -> o.requires = v, o -> o.requires, (o, p) -> o.requires = p.requires)
                    .documentation("A gate asked of the LOADER as each load is placed: once a loader it passes for places material, the pile is marked to keep working while nobody is there, and the mark stays with the pile until it is emptied, so a loader who later loses what the gate asks, or another player topping the pile up, never stops it. A pile only ever loaded by players the gate refuses is worked attended only. Absent = every pile works unattended.").add()
                    .appendInherited(new KeyedCodec<>("MaxQuantity", COUNT_CODEC, false),
                            (o, v) -> o.maxQuantity = v, o -> o.maxQuantity, (o, p) -> o.maxQuantity = p.maxQuantity)
                    .documentation("How much input one load hands to unattended work, counted in input units: Base plus its weighted Factors, read of the LOADER as each load is placed, held in Clamp and rounded. Each load sets the allowance afresh, settling spends it, and once it is spent the pile waits for its next load (or works attended). The pile itself may hold more: what is over the allowance stays for the next load or a worker. Absent = the whole pile.").add()
                    .appendInherited(new KeyedCodec<>("GatherMaxCycles", COUNT_CODEC, false),
                            (o, v) -> o.gatherMaxCycles = v, o -> o.gatherMaxCycles, (o, p) -> o.gatherMaxCycles = p.gatherMaxCycles)
                    .documentation("The most accrued cycles one gather pays out, read of the GATHERER: Base plus its weighted Factors, held in Clamp and rounded, never below one. MaxCycles still caps each settle; this replaces it at the gather end only, so whoever gathers can be paid for more (or fewer) of the cycles the pile worked. Absent = MaxCycles.").add()
                    .build();

            @Nonnull
            public static Unattended of(@Nullable Boolean enabled, @Nullable Integer maxCycles,
                    @Nullable Long catchUpMaxMs) {
                return of(enabled, maxCycles, catchUpMaxMs, null, null, null);
            }

            /** Every leaf at once: the shape an extension's per-leaf overlay builds. */
            @Nonnull
            public static Unattended of(@Nullable Boolean enabled, @Nullable Integer maxCycles,
                    @Nullable Long catchUpMaxMs, @Nullable Requires requires, @Nullable FactorFormula maxQuantity,
                    @Nullable FactorFormula gatherMaxCycles) {
                Unattended u = new Unattended();
                u.enabled = enabled;
                u.maxCycles = maxCycles;
                u.catchUpMaxMs = catchUpMaxMs;
                u.requires = requires;
                u.maxQuantity = maxQuantity;
                u.gatherMaxCycles = gatherMaxCycles;
                return u;
            }

            /** The gate a loader must pass for a pile to work unattended; null = every pile does. */
            @Nullable
            public Requires getRequires() {
                return requires;
            }

            /** True when a {@link #requires} gate that asks something is authored. */
            public boolean hasRequires() {
                return requires != null && !requires.isEmpty();
            }

            /** The per-load allowance formula (input units, read of the loader); null = the whole pile. */
            @Nullable
            public FactorFormula getMaxQuantity() {
                return maxQuantity;
            }

            /** The gather-end cycle ceiling formula (read of the gatherer); null = {@link #effectiveMaxCycles()}. */
            @Nullable
            public FactorFormula getGatherMaxCycles() {
                return gatherMaxCycles;
            }

            @Nullable
            public Boolean getEnabled() {
                return enabled;
            }

            /** {@link #enabled}, reader-defaulted to {@code true} when null (an authored group means on). */
            public boolean effectiveEnabled() {
                return enabled == null || enabled;
            }

            @Nullable
            public Integer getMaxCycles() {
                return maxCycles;
            }

            /** {@link #maxCycles} with the {@value #DEFAULT_MAX_CYCLES} reader default (a non-positive authored value reads as the default too). */
            public int effectiveMaxCycles() {
                return maxCycles != null && maxCycles > 0 ? maxCycles : DEFAULT_MAX_CYCLES;
            }

            @Nullable
            public Long getCatchUpMaxMs() {
                return catchUpMaxMs;
            }

            /** {@link #catchUpMaxMs} with the {@value #DEFAULT_CATCH_UP_MAX_MS}ms (24h) reader default. */
            public long effectiveCatchUpMaxMs() {
                return catchUpMaxMs != null && catchUpMaxMs > 0 ? catchUpMaxMs : DEFAULT_CATCH_UP_MAX_MS;
            }
        }
    }

    /**
     * The ONE transform an action performs: its conversions (authored and/or derived from the
     * engine's own native crafting recipes) plus the output-quantity {@link Yield}. Its EFFECTIVE
     * conversions ({@code StationCatalog.resolvedConversions}) are authored {@link #conversions}
     * FIRST, then any {@link FromCrafting}-derived ones.
     *
     * <p><b>One recipe per action.</b> Two transforms means two actions, which is cheap because an
     * action carries no boilerplate to repeat. There is deliberately no per-recipe tool override:
     * the ACTION's own {@code Tool} is the gate, so "which tool" and "which transform" are answered
     * in the same place a reader is already looking.
     *
     * <p><b>{@link #yield} belongs to the recipe</b>: what a station yields is a property of the
     * transform that produces it, not of how that transform was discovered.
     */
    public static final class Recipe {
        @Nullable protected Conversion[] conversions;
        @Nullable protected FromCrafting fromCrafting;
        @Nullable protected Fallback fallback;
        @Nullable protected Yield yield;
        @Nullable protected Doneness doneness;
        @Nullable protected StationStep.Repeat batch;

        public static final BuilderCodec<Recipe> CODEC = BuilderCodec.builder(Recipe.class, Recipe::new)
                .appendInherited(new KeyedCodec<>("Conversions",
                                new ArrayCodec<>(Conversion.CODEC, Conversion[]::new), false),
                        (o, v) -> o.conversions = v, o -> o.conversions,
                        (o, p) -> o.conversions = p.conversions)
                .documentation("Hand-authored input-to-output conversions, evaluated FIRST (before any FromCrafting-derived ones).").add()
                .appendInherited(new KeyedCodec<>("FromCrafting", FromCrafting.CODEC, false),
                        (o, v) -> o.fromCrafting = v, o -> o.fromCrafting,
                        (o, p) -> o.fromCrafting = p.fromCrafting)
                .documentation("Derive additional Conversions from the engine's own native recipes, standalone recipe files and item-authored ones alike, each row carrying that recipe's full outputs at native quantities; null = no derivation.").add()
                .appendInherited(new KeyedCodec<>("Fallback", Fallback.CODEC, false),
                        (o, v) -> o.fallback = v, o -> o.fallback, (o, p) -> o.fallback = p.fallback)
                .documentation("What a placed piece that NO authored or derived row covers falls back to: a share of its own crafting recipe, then consumption with no conversion output (the action's Bonus rolls are its payout). Custody-routed only. Null = an uncovered piece is refused.")
                .metadata(new UIEditorSectionStart("Fallback")).add()
                .appendInherited(new KeyedCodec<>("Yield", Yield.CODEC, false),
                        (o, v) -> o.yield = v, o -> o.yield, (o, p) -> o.yield = p.yield)
                .documentation("Per-cycle output-quantity transform applied to whichever of THIS recipe's conversions runs (authored or derived): Base replaces the primary (first) output's quantity only, Scale/Min/Max apply to every output. Null = each conversion's own authored quantities, unchanged.").add()
                .appendInherited(new KeyedCodec<>("Doneness", Doneness.CODEC, false),
                        (o, v) -> o.doneness = v, o -> o.doneness, (o, p) -> o.doneness = p.doneness)
                .documentation("The default ready window every conversion without its own Doneness leaf inherits (derived rows included); a conversion-level leaf wins. Null = no default window.")
                .metadata(new UIEditorSectionStart("Doneness")).add()
                .appendInherited(new KeyedCodec<>("Batch", StationStep.Repeat.CODEC, false),
                        (o, v) -> o.batch = v, o -> o.batch, (o, p) -> o.batch = p.batch)
                .documentation("How many conversions a cycle runs at once, in the Repeat shape (a fixed Times, or Min plus the weighted Factors held in Max), read of the worker each cycle: the classic loop's batch, and the default of every Convert beat that authors no Batch of its own. Every conversion of a batch is the one matched row, so each takes its own input of the very item or family that row converts and never another material; a cycle runs as many as the pile or the bag can feed and the outputs fit, at least one. The Bonus still rolls once a cycle. An unattended settle runs the authored count (Times, else Min). Absent = one.").add()
                .build();

        @Nonnull
        public static Recipe of(@Nullable Conversion[] conversions) {
            return of(conversions, null);
        }

        @Nonnull
        public static Recipe of(@Nullable Conversion[] conversions, @Nullable FromCrafting fromCrafting) {
            return of(conversions, fromCrafting, null);
        }

        @Nonnull
        public static Recipe of(@Nullable Conversion[] conversions, @Nullable FromCrafting fromCrafting,
                @Nullable Yield yield) {
            return of(conversions, fromCrafting, yield, null);
        }

        /** As above, plus the recipe-level {@link Doneness} default. */
        @Nonnull
        public static Recipe of(@Nullable Conversion[] conversions, @Nullable FromCrafting fromCrafting,
                @Nullable Yield yield, @Nullable Doneness doneness) {
            Recipe r = new Recipe();
            r.conversions = conversions;
            r.fromCrafting = fromCrafting;
            r.yield = yield;
            r.doneness = doneness;
            return r;
        }

        /** Every leaf at once: the shape an extension's per-leaf {@code Recipe} overlay builds. */
        @Nonnull
        public static Recipe of(@Nullable Conversion[] conversions, @Nullable FromCrafting fromCrafting,
                @Nullable Fallback fallback, @Nullable Yield yield, @Nullable Doneness doneness,
                @Nullable StationStep.Repeat batch) {
            Recipe r = of(conversions, fromCrafting, yield, doneness);
            r.fallback = fallback;
            r.batch = batch;
            return r;
        }

        /** Java-side test/fixture helper for the {@link #batch} leaf; not part of any codec fold. */
        @Nonnull
        public Recipe withBatch(@Nullable StationStep.Repeat batch) {
            this.batch = batch;
            return this;
        }

        /** How many conversions a cycle runs at once (the classic loop's, and every Convert beat's default); null = one. */
        @Nullable
        public StationStep.Repeat getBatch() {
            return batch;
        }

        /** Java-side test/fixture helper for the {@link Fallback} group; not part of any codec fold. */
        @Nonnull
        public Recipe withFallback(@Nullable Fallback fallback) {
            this.fallback = fallback;
            return this;
        }

        @Nullable
        public Conversion[] getConversions() {
            return conversions;
        }

        @Nullable
        public FromCrafting getFromCrafting() {
            return fromCrafting;
        }

        /** The fallback routes for a placed piece no row covers; null = an uncovered piece is refused. */
        @Nullable
        public Fallback getFallback() {
            return fallback;
        }

        /** The per-cycle output-quantity transform; null = no transform (authored quantities stand). */
        @Nullable
        public Yield getYield() {
            return yield;
        }

        /** The recipe-level {@link Doneness} default (per-leaf, conversion wins); null = no default window. */
        @Nullable
        public Doneness getDoneness() {
            return doneness;
        }

        /** True when this recipe can actually produce something (authored conversions or a derive rule). */
        public boolean isRunnable() {
            return (conversions != null && conversions.length > 0) || fromCrafting != null;
        }
    }

    /**
     * The FALLBACK ROUTES for a placed piece that no authored or derived row covers, tried in order
     * once the row scan finds nothing for it: a {@link CraftingShare} of the piece's OWN crafting
     * recipe (the tier-2 route), then {@link EssenceOnly} consumption with no conversion output at
     * all (the tier-3 route, whose whole payout is the action's {@code Bonus} rolls). Authored rows
     * (tier 0) and derived rows (tier 1) always outrank both, which is how a fourth party overrides
     * any one piece: author a row for it, on the station or through an extension's
     * {@code Conversions} payload.
     *
     * <p><b>Scoped twice.</b> {@link #input} is the gear filter (the shared matcher, its
     * {@code Except} hole included): a piece outside it never falls back. And every fallback runs
     * behind the engine's METADATA GUARD: a stack carrying a metadata key no mod declared
     * disposable on the library's list (wear is not metadata, and a stamper's keys are declared
     * when it registers), or whose keys cannot be read, is refused, so a container with something
     * inside it is never unmade. Both routes read the REAL placed stack, so they are
     * custody-routed only.
     */
    public static final class Fallback {
        @Nullable protected ActionInput input;
        @Nullable protected CraftingShare craftingShare;
        @Nullable protected EssenceOnly essenceOnly;

        public static final BuilderCodec<Fallback> CODEC = BuilderCodec.builder(Fallback.class, Fallback::new)
                .appendInherited(new KeyedCodec<>("Input", ActionInput.CODEC, false),
                        (o, v) -> o.input = v, o -> o.input, (o, p) -> o.input = p.input)
                .documentation("The gear filter both fallback routes are scoped to (ItemId | ResourceTypeId | Tags | Function | Quality, match = ANY, minus its Except hole). Absent = any placed piece the metadata guard accepts.").add()
                .appendInherited(new KeyedCodec<>("CraftingShare", CraftingShare.CODEC, false),
                        (o, v) -> o.craftingShare = v, o -> o.craftingShare, (o, p) -> o.craftingShare = p.craftingShare)
                .documentation("Give back a share of the piece's OWN crafting recipe inputs (tier 2, tried before EssenceOnly). Absent = this route is off.").add()
                .appendInherited(new KeyedCodec<>("EssenceOnly", EssenceOnly.CODEC, false),
                        (o, v) -> o.essenceOnly = v, o -> o.essenceOnly, (o, p) -> o.essenceOnly = p.essenceOnly)
                .documentation("Consume the piece with NO conversion output (tier 3, the last resort); the action's Bonus rolls are its whole payout. Authoring the group turns it on. Absent = this route is off.").add()
                .build();

        @Nonnull
        public static Fallback of(@Nullable ActionInput input, @Nullable CraftingShare craftingShare,
                @Nullable EssenceOnly essenceOnly) {
            Fallback f = new Fallback();
            f.input = input;
            f.craftingShare = craftingShare;
            f.essenceOnly = essenceOnly;
            return f;
        }

        /** The gear filter; null = any piece the metadata guard accepts. */
        @Nullable
        public ActionInput getInput() {
            return input;
        }

        @Nullable
        public CraftingShare getCraftingShare() {
            return craftingShare;
        }

        @Nullable
        public EssenceOnly getEssenceOnly() {
            return essenceOnly;
        }

        /** True when the crafting-share route is authored with a usable share. */
        public boolean hasCraftingShare() {
            return craftingShare != null && craftingShare.effectiveShare() > 0.0;
        }

        /** True when the essence-only route is on. */
        public boolean hasEssenceOnly() {
            return essenceOnly != null && essenceOnly.effectiveEnabled();
        }

        /** True when at least one route is on; a group with neither falls back to nothing. */
        public boolean hasAnyRoute() {
            return hasCraftingShare() || hasEssenceOnly();
        }

        /**
         * The crafting-share route: the piece comes apart into {@link #share} of every exact-item
         * line of its own crafting recipe. The rounding rule is stated once: each line's quantity is
         * {@code floor(quantity * Share / OutputQuantity)}, where {@code OutputQuantity} is how many
         * pieces that recipe makes per craft (so a batch recipe pays per piece, never the whole
         * batch's share), a line that rounds to nothing is dropped, and a recipe whose every line
         * rounds to nothing makes this route not apply (the piece falls through to
         * {@link EssenceOnly}). A family or tag line names no item to give back and is dropped too.
         */
        public static final class CraftingShare {
            @Nullable protected Double share;
            @Nullable protected Requires preferWhen;
            @Nullable protected ContributionScale ladder;

            public static final BuilderCodec<CraftingShare> CODEC =
                    BuilderCodec.builder(CraftingShare.class, CraftingShare::new)
                            .appendInherited(new KeyedCodec<>("Share", Codec.DOUBLE, false),
                                    (o, v) -> o.share = v, o -> o.share, (o, p) -> o.share = p.share)
                            .documentation("The fraction of each exact-item line of the piece's own crafting recipe given back, in (0, 1]: each line becomes floor(Quantity x Share / OutputQuantity), OutputQuantity being how many pieces the recipe makes per craft (a batch recipe pays per piece); a line that rounds to nothing is dropped, and a recipe with no line left does not take this route.")
                            .addValidator(CodecWarnValidators.positive("Recipe.Fallback.CraftingShare.Share should be positive; a non-positive share switches the route off.")).add()
                            .appendInherited(new KeyedCodec<>("PreferWhen", Requires.CODEC, false),
                                    (o, v) -> o.preferWhen = v, o -> o.preferWhen, (o, p) -> o.preferWhen = p.preferWhen)
                            .documentation("A gate asked of the worker as the piece is unmade: when it PASSES this route is tried BEFORE the authored and derived rows, so the piece gives back its share even where a row covers it; when it fails, cannot be answered or nobody is working (an unattended settle) the route keeps its place after the rows. A preferred route that does not apply to the piece (no recipe, every line rounding to nothing) falls back to the usual order. Absent = never preferred.").add()
                            .appendInherited(new KeyedCodec<>("Ladder", ContributionScale.CODEC, false),
                                    (o, v) -> o.ladder = v, o -> o.ladder, (o, p) -> o.ladder = p.ladder)
                            .documentation("A ladder read of the worker (Factors summed, the highest reached Floor's Scale) that MULTIPLIES Share whenever this route runs, held at 1: a larger or smaller share for whoever the ladder names. No floor reached, or nobody working, = Share as authored.").add()
                            .build();

            @Nonnull
            public static CraftingShare of(@Nullable Double share) {
                return of(share, null, null);
            }

            /** Every leaf at once: the shape an extension's per-leaf overlay builds. */
            @Nonnull
            public static CraftingShare of(@Nullable Double share, @Nullable Requires preferWhen,
                    @Nullable ContributionScale ladder) {
                CraftingShare c = new CraftingShare();
                c.share = share;
                c.preferWhen = preferWhen;
                c.ladder = ladder;
                return c;
            }

            @Nullable
            public Double getShare() {
                return share;
            }

            /** The gate that puts this route ahead of the rows for the worker it passes for; null = never preferred. */
            @Nullable
            public Requires getPreferWhen() {
                return preferWhen;
            }

            /** The per-worker multiplier on {@link #share}; null = the authored share. */
            @Nullable
            public ContributionScale getLadder() {
                return ladder;
            }

            /** {@link #effectiveShare()} times {@code scale}, held at 1; a non-positive or non-finite scale reads as 1. */
            public double effectiveShare(double scale) {
                double base = effectiveShare();
                if (base <= 0.0 || !Double.isFinite(scale) || scale <= 0.0) {
                    return base;
                }
                return Math.min(1.0, base * scale);
            }

            /** {@link #share} as a usable fraction: 0 when absent or non-positive (the route is off), else the authored value. */
            public double effectiveShare() {
                return share != null && Double.isFinite(share) && share > 0.0 ? share : 0.0;
            }
        }

        /**
         * The essence-only route: AUTHORING THIS GROUP AT ALL OPTS IN ({@link #enabled}
         * reader-defaults to {@code true}, the group-presence-means-on idiom); the leaf survives so a
         * native {@code Parent} child can switch the route off while inheriting the rest.
         */
        public static final class EssenceOnly {
            @Nullable protected Boolean enabled;
            @Nullable protected Requires preferWhen;

            public static final BuilderCodec<EssenceOnly> CODEC =
                    BuilderCodec.builder(EssenceOnly.class, EssenceOnly::new)
                            .appendInherited(new KeyedCodec<>("Enabled", Codec.BOOLEAN, false),
                                    (o, v) -> o.enabled = v, o -> o.enabled, (o, p) -> o.enabled = p.enabled)
                            .metadata(EditorSchema.defaultValue(true))
                            .documentation("Whether the essence-only route applies. Reader-defaults to TRUE when this group is authored; author false to inherit a Parent's group with the route switched off.").add()
                            .appendInherited(new KeyedCodec<>("PreferWhen", Requires.CODEC, false),
                                    (o, v) -> o.preferWhen = v, o -> o.preferWhen, (o, p) -> o.preferWhen = p.preferWhen)
                            .documentation("A gate asked of the worker as the piece is unmade: when it PASSES this route is tried BEFORE the authored and derived rows (after a preferred CraftingShare), so the piece gives back nothing of its own and the Bonus rolls are its whole payout; when it fails, cannot be answered or nobody is working the route keeps its place as the last resort. Absent = never preferred.").add()
                            .build();

            @Nonnull
            public static EssenceOnly of(@Nullable Boolean enabled) {
                return of(enabled, null);
            }

            /** Both leaves at once: the shape an extension's per-leaf overlay builds. */
            @Nonnull
            public static EssenceOnly of(@Nullable Boolean enabled, @Nullable Requires preferWhen) {
                EssenceOnly e = new EssenceOnly();
                e.enabled = enabled;
                e.preferWhen = preferWhen;
                return e;
            }

            @Nullable
            public Boolean getEnabled() {
                return enabled;
            }

            /** The gate that puts this route ahead of the rows for the worker it passes for; null = never preferred. */
            @Nullable
            public Requires getPreferWhen() {
                return preferWhen;
            }

            /** {@link #enabled}, reader-defaulted to {@code true} when null (an authored group means on). */
            public boolean effectiveEnabled() {
                return enabled == null || enabled;
            }
        }
    }

    /**
     * The per-cycle OUTPUT-QUANTITY transform, applied to whichever conversion a real cycle runs -
     * authored {@code Conversions} and {@code FromCrafting}-derived ones alike, which is exactly why
     * it sits on {@link Recipe} rather than inside {@link FromCrafting}: what a station YIELDS is a
     * property of the recipe, not of how that recipe was discovered.
     *
     * <p><b>Purely DETERMINISTIC, four leaves.</b> {@code Base} (or the conversion's own authored
     * quantity when {@code Base} is absent) is multiplied by {@code Scale}, floored to a whole item,
     * then clamped into {@code [Min, Max]}. A floor of 1 output is ALWAYS enforced underneath - a
     * conversion that consumed its inputs and produced nothing is item loss, never a tuning outcome.
     * Reading this group tells an author exactly how much a cycle makes, with nothing left to chance.
     *
     * <p><b>Everything conditional or probabilistic is a {@code Roll} instead</b>, in the action's
     * {@code Bonus} group: a Roll already carries the richer vocabulary ({@code Trigger},
     * {@code Conditions}, {@code Chance}, {@code Ladder}, {@code Grants}), and its
     * {@code Grants.OutputItems} grants N ADDITIVE items of the cycle's own primary output. So "a
     * better tool yields more" and "sometimes you get an extra" are both authored as visible rolls
     * beside the deterministic number, rather than hidden inside it.
     */
    public static final class Yield {
        @Nullable protected Integer base;
        @Nullable protected Double scale;
        @Nullable protected Integer min;
        @Nullable protected Integer max;
        @Nullable protected ContributionScale ladder;

        /** The absolute floor on a produced quantity - see this class's javadoc (item-loss guard, not a knob). */
        public static final int ABSOLUTE_MIN = 1;

        public static final BuilderCodec<Yield> CODEC = BuilderCodec.builder(Yield.class, Yield::new)
                .appendInherited(new KeyedCodec<>("Base", Codec.INTEGER, false),
                        (o, v) -> o.base = v, o -> o.base, (o, p) -> o.base = p.base)
                .documentation("Flat output quantity per conversion BEFORE Scale; null = use each conversion's own authored output quantity.").add()
                .appendInherited(new KeyedCodec<>("Scale", Codec.DOUBLE, false),
                        (o, v) -> o.scale = v, o -> o.scale, (o, p) -> o.scale = p.scale)
                .documentation("Multiplier on the base quantity, floored to a whole item; reader-defaults to 1.0 (no scaling).").add()
                .appendInherited(new KeyedCodec<>("Min", Codec.INTEGER, false),
                        (o, v) -> o.min = v, o -> o.min, (o, p) -> o.min = p.min)
                .documentation("Lower clamp on the final quantity; null = the engine's own 1-item floor.").add()
                .appendInherited(new KeyedCodec<>("Max", Codec.INTEGER, false),
                        (o, v) -> o.max = v, o -> o.max, (o, p) -> o.max = p.max)
                .documentation("Upper clamp on the final quantity; null = uncapped.").add()
                .appendInherited(new KeyedCodec<>("Ladder", ContributionScale.CODEC, false),
                        (o, v) -> o.ladder = v, o -> o.ladder, (o, p) -> o.ladder = p.ladder)
                .documentation("A ladder read of the worker each cycle (Factors summed, the highest reached Floor's Scale) that MULTIPLIES Scale, before the floor to a whole item and the clamps: more or less of a cycle's output for whoever the ladder names, the one-item floor kept. No floor reached, or an unattended settle, = Scale as authored.").add()
                .build();

        @Nonnull
        public static Yield of(@Nullable Integer base, @Nullable Double scale,
                @Nullable Integer min, @Nullable Integer max) {
            return of(base, scale, min, max, null);
        }

        /** Every leaf at once: the shape an extension's per-leaf overlay builds. */
        @Nonnull
        public static Yield of(@Nullable Integer base, @Nullable Double scale,
                @Nullable Integer min, @Nullable Integer max, @Nullable ContributionScale ladder) {
            Yield y = new Yield();
            y.base = base;
            y.scale = scale;
            y.min = min;
            y.max = max;
            y.ladder = ladder;
            return y;
        }

        /** The per-worker multiplier on {@link #scale}; null = the authored scale for everyone. */
        @Nullable
        public ContributionScale getLadder() {
            return ladder;
        }

        /** Flat per-conversion base quantity; null = defer to the conversion's own authored quantity. */
        @Nullable
        public Integer getBase() {
            return base;
        }

        /** Multiplier on the base quantity; null = the neutral {@code 1.0}. */
        @Nullable
        public Double getScale() {
            return scale;
        }

        /** Reader-defaulted {@link #getScale()} (neutral 1.0 when absent or non-finite/non-positive). */
        public double effectiveScale() {
            return scale != null && Double.isFinite(scale) && scale > 0.0 ? scale : 1.0;
        }

        @Nullable
        public Integer getMin() {
            return min;
        }

        @Nullable
        public Integer getMax() {
            return max;
        }
    }

    /**
     * The optional READY WINDOW on produced output: after a cycle lands its output in a custody
     * pile, the batch sits collectable for {@link #readyMs} of WORLD GAME TIME, then degrades once
     * to the {@link #overdone} items if nobody gathered it. ONE unambiguous window - no stages, no
     * second timer. Authorable at TWO altitudes with PER-LEAF precedence: on a {@link Conversion}
     * (that row's own window) and on the {@link Recipe} (the default every row without its own
     * leaf inherits, {@code FromCrafting}-derived rows included) - the conversion-level leaf wins,
     * mirroring the per-cycle time precedence chain. Resolve through {@link #resolve}.
     *
     * <p><b>The clock is world GAME time, never wall clock</b>: game time stands still while the
     * server is down, so an outage cooks and burns nothing - a batch mid-window at shutdown is
     * exactly as done at the next boot as it was at the stop.
     *
     * <p>Both leaves are independent: {@link #readyMs} with no {@link #overdone} is legal and
     * purely presentational (the Ready look and moment, nothing ever degrades); {@link #overdone}
     * with no reachable {@code ReadyMs} never opens a window (the validator warns). An
     * {@code Overdone} entry follows the OUTPUT route rules: exact {@code ItemId} only - an entry
     * authoring no route, a {@code ResourceTypeId}, or {@code Tags} is warned about and ignored.
     */
    public static final class Doneness {
        @Nullable protected Long readyMs;
        @Nullable protected Ingredient[] overdone;

        public static final BuilderCodec<Doneness> CODEC = BuilderCodec.builder(Doneness.class, Doneness::new)
                .appendInherited(new KeyedCodec<>("ReadyMs", Codec.LONG, false),
                        (o, v) -> o.readyMs = v, o -> o.readyMs, (o, p) -> o.readyMs = p.readyMs)
                .documentation("How long, in world GAME-TIME milliseconds, a produced batch sits Ready in its custody pile before degrading. Game time stands still while the server is down, so an outage never burns anything. Omit for no window (output waits indefinitely).")
                .addValidator(CodecWarnValidators.positive("Doneness.ReadyMs should be positive; a non-positive value opens no window.")).add()
                .appendInherited(new KeyedCodec<>("Overdone",
                                new ArrayCodec<>(Ingredient.CODEC, Ingredient[]::new), false),
                        (o, v) -> o.overdone = v, o -> o.overdone, (o, p) -> o.overdone = p.overdone)
                .documentation("What the windowed pile collapses to once the window expires: exact-ItemId entries, each Quantity scaled by the number of batches produced into the window. Omit to make the window purely presentational (the Ready look and moment, nothing degrades).").add()
                .afterDecode((Doneness doneness, ExtraInfo extraInfo) -> {
                    if (doneness.overdone == null) {
                        return;
                    }
                    for (Ingredient entry : doneness.overdone) {
                        if (entry != null && !entry.hasItemRoute()) {
                            extraInfo.getValidationResults().warn(
                                    "Doneness.Overdone entries must author an exact ItemId (an output route);"
                                            + " a route-less, ResourceTypeId, or Tags entry is ignored.");
                        }
                    }
                })
                .build();

        /** Java-side factory; sets the same fields the codec fills. */
        @Nonnull
        public static Doneness of(@Nullable Long readyMs, @Nullable Ingredient[] overdone) {
            Doneness d = new Doneness();
            d.readyMs = readyMs;
            d.overdone = overdone;
            return d;
        }

        /**
         * The PER-LEAF fold of the two authoring altitudes: the conversion-level leaf where
         * authored, else the recipe-level default (so a derived row, or an authored row with no
         * {@code Doneness} group at all, inherits {@code Recipe.Doneness} whole, and a row
         * authoring only one leaf still inherits the other). {@code null} when neither altitude
         * authors the group.
         */
        @Nullable
        public static Doneness resolve(@Nullable Doneness conversionLevel, @Nullable Doneness recipeLevel) {
            if (conversionLevel == null) {
                return recipeLevel;
            }
            if (recipeLevel == null) {
                return conversionLevel;
            }
            Doneness d = new Doneness();
            d.readyMs = conversionLevel.readyMs != null ? conversionLevel.readyMs : recipeLevel.readyMs;
            d.overdone = conversionLevel.overdone != null ? conversionLevel.overdone : recipeLevel.overdone;
            return d;
        }

        /** The window length in game-time ms, or null for no window. */
        @Nullable
        public Long getReadyMs() {
            return readyMs;
        }

        /** The authored degrade result (exact-ItemId entries; invalid entries are ignored at settle), or null. */
        @Nullable
        public Ingredient[] getOverdone() {
            return overdone;
        }

        /** True when a positive {@link #readyMs} is authored - the window can actually open. */
        public boolean hasReadyWindow() {
            return readyMs != null && readyMs > 0;
        }
    }

    /**
     * Derive-from-native rule (seam wave decision 51c/52, native-recipe composition): Conversions are
     * derived from the engine's OWN recipe truth by reference. A recipe is selected when it scopes to
     * one of this station's {@link #benches} (native {@code BenchRequirement} id match) AND its
     * category intersects {@link #categories} AND its declared {@link #types} include the recipe's
     * kind; a derived conversion carries the native recipe's own one-per-craft output, and
     * {@link Recipe#getYield()} is where a station retunes that yield.
     *
     * <p><b>Native-time pacing ({@link #nativeTime}, decision 52):</b> native recipes drive WHAT is
     * produced, but a STATION owns the PACE - vanilla planks craft instantly, the sawmill's slower
     * diegetic loop IS the value. {@link NativeTime} is the LINEAR transform (y = m*x + b:
     * {@code Scale}*x + {@code OffsetMs}) over a derived recipe's own {@code TimeSeconds}, with
     * defaults intended to keep stations MEANINGFULLY SLOWER than vanilla.
     *
     * <p><b>Per-cycle time resolution precedence</b> (documented here, applied engine-side):
     * an authored {@code Conversion.DurationMs} &gt; this {@link NativeTime} linear transform over the
     * recipe's {@code TimeSeconds} &gt; the station-level {@code Work.CycleMs} fallback.
     */
    public static final class FromCrafting {
        /** The two recipe kinds a station may derive (decision 51c). */
        public static final String TYPE_CRAFTING = "Crafting";
        public static final String TYPE_PROCESSING = "Processing";

        @Nullable protected String[] categories;
        @Nullable protected String[] benches;
        @Nullable protected String[] types;
        @Nullable protected NativeTime nativeTime;

        public static final BuilderCodec<FromCrafting> CODEC = BuilderCodec.builder(FromCrafting.class, FromCrafting::new)
                .appendInherited(new KeyedCodec<>("Categories", new ArrayCodec<>(Codec.STRING, String[]::new), false),
                        (o, v) -> o.categories = v, o -> o.categories, (o, p) -> o.categories = p.categories)
                .documentation("Native recipe categories to derive Conversions from (e.g. 'WoodPlanks'); a pack-added category in the set just works.").add()
                .appendInherited(new KeyedCodec<>("Benches", new ArrayCodec<>(Codec.STRING, String[]::new), false),
                        (o, v) -> o.benches = v, o -> o.benches, (o, p) -> o.benches = p.benches)
                .documentation("Native BenchRequirement bench ids this station's recipes scope to (id-ref-only string match).").add()
                .appendInherited(new KeyedCodec<>("Types", new ArrayCodec<>(Codec.STRING, String[]::new), false),
                        (o, v) -> o.types = v, o -> o.types, (o, p) -> o.types = p.types)
                .metadata(EditorSchema.oneOf(TYPE_CRAFTING, TYPE_PROCESSING))
                .documentation("The recipe kinds to derive: 'Crafting' and/or 'Processing'; absent = both.").add()
                .appendInherited(new KeyedCodec<>("NativeTime", NativeTime.CODEC, false),
                        (o, v) -> o.nativeTime = v, o -> o.nativeTime, (o, p) -> o.nativeTime = p.nativeTime)
                .documentation("Linear transform (Scale*TimeSeconds + OffsetMs) over each derived recipe's native time; defaults stay slower than vanilla.").add()
                .build();

        @Nonnull
        public static FromCrafting of(@Nullable String[] categories) {
            return of(categories, null, null, null);
        }

        @Nonnull
        public static FromCrafting of(@Nullable String[] categories,
                @Nullable String[] benches, @Nullable String[] types, @Nullable NativeTime nativeTime) {
            FromCrafting f = new FromCrafting();
            f.categories = categories;
            f.benches = benches;
            f.types = types;
            f.nativeTime = nativeTime;
            return f;
        }

        @Nullable
        public String[] getCategories() {
            return categories;
        }

        /** Native BenchRequirement bench ids this station's derived recipes scope to (id-ref-only); null = none. */
        @Nullable
        public String[] getBenches() {
            return benches;
        }

        /** The recipe kinds to derive ({@code Crafting}/{@code Processing}); null/empty = both. */
        @Nullable
        public String[] getTypes() {
            return types;
        }

        /** The linear native-time pacing transform; null = no native-time pacing (fall to Work.CycleMs). */
        @Nullable
        public NativeTime getNativeTime() {
            return nativeTime;
        }

        /**
         * The linear native-time pacing transform (decision 52, y = m*x + b): a derived recipe's
         * effective per-cycle time = {@code Scale * (recipe TimeSeconds in ms) + OffsetMs}.
         * {@link #scale} is the multiplier (m); {@link #offsetMs} is the additive floor (b) in
         * milliseconds. The DEFAULTS deliberately keep a station slower than vanilla's instant craft:
         * a null {@link #scale} reader-defaults to {@link #DEFAULT_SCALE} and a null {@link #offsetMs}
         * to {@link #DEFAULT_OFFSET_MS}, so even an empty {@code NativeTime: {}} group stretches native
         * time rather than leaving it instant. Overall precedence (engine-side): an authored
         * {@code Conversion.DurationMs} &gt; this transform &gt; {@code Work.CycleMs}.
         */
        public static final class NativeTime {
            /** Default multiplier when {@link #scale} is omitted (stretches native time; slower than vanilla). */
            public static final double DEFAULT_SCALE = 1.0;
            /** Default additive floor in ms when {@link #offsetMs} is omitted (a non-instant diegetic beat). */
            public static final long DEFAULT_OFFSET_MS = 2000L;

            @Nullable protected Double scale;
            @Nullable protected Long offsetMs;

            public static final BuilderCodec<NativeTime> CODEC = BuilderCodec.builder(NativeTime.class, NativeTime::new)
                    .appendInherited(new KeyedCodec<>("Scale", Codec.DOUBLE, false),
                            (o, v) -> o.scale = v, o -> o.scale, (o, p) -> o.scale = p.scale)
                    .documentation("Multiplier (m) on the recipe's native time; reader-defaults to 1.0 (stretch, never speed up below vanilla).").add()
                    .appendInherited(new KeyedCodec<>("OffsetMs", Codec.LONG, false),
                            (o, v) -> o.offsetMs = v, o -> o.offsetMs, (o, p) -> o.offsetMs = p.offsetMs)
                    .documentation("Additive floor (b) in milliseconds added after scaling; reader-defaults to 2000 so a station is never instant like vanilla.").add()
                    .build();

            @Nonnull
            public static NativeTime of(@Nullable Double scale, @Nullable Long offsetMs) {
                NativeTime n = new NativeTime();
                n.scale = scale;
                n.offsetMs = offsetMs;
                return n;
            }

            @Nullable
            public Double getScale() {
                return scale;
            }

            @Nullable
            public Long getOffsetMs() {
                return offsetMs;
            }

            /** {@link #scale}, reader-defaulted to {@link #DEFAULT_SCALE} when null/non-positive. */
            public double effectiveScale() {
                return scale != null && scale > 0 ? scale : DEFAULT_SCALE;
            }

            /** {@link #offsetMs}, reader-defaulted to {@link #DEFAULT_OFFSET_MS} when null/negative. */
            public long effectiveOffsetMs() {
                return offsetMs != null && offsetMs >= 0 ? offsetMs : DEFAULT_OFFSET_MS;
            }
        }
    }

    /**
     * One native-shaped input-to-output conversion, both sides an {@link Ingredient} ARRAY matching
     * vanilla {@code CraftingRecipe.Input}/{@code Output}: an {@code Input} entry is exactly one of
     * {@code ItemId}/{@code ResourceTypeId}, an {@code Output} entry is always an exact
     * {@code ItemId}. Multi-input ("2 planks + 1 nail -&gt; 1 crate") and multi-output (a main
     * product plus a byproduct) both author directly, and {@code StationRecipeDeriver} derives
     * multi-input native recipes rather than skipping them.
     *
     * <p>The conversion is ALL-OR-NOTHING per cycle: the runnable check requires every input
     * available AND room for every output before a cycle starts.
     *
     * <p><b>{@link #durationMs} (seam wave decision 52):</b> the OPTIONAL per-conversion authored
     * pace override in milliseconds - the HIGHEST-precedence time source. Per-cycle time resolution
     * precedence: an authored {@code DurationMs} &gt; a {@code FromCrafting.NativeTime} linear
     * transform over a derived recipe's {@code TimeSeconds} &gt; the station-level {@code Work.CycleMs}.
     * Null = this conversion has no authored pace (fall to the next precedence tier).
     *
     * <p><b>{@link #category} (selection wave, decision 56):</b> the OPTIONAL source-category tag a
     * multi-output station groups conversions by for the sneak+F output PICKER. The
     * {@code StationRecipeDeriver} STAMPS each derived conversion with its native source category
     * (the matched recipe category, else the matched bench id when the recipe carries no category);
     * a hand-authored conversion MAY author it directly. Null = untagged (the conversion belongs to
     * no named category, so it is only ever produced by the unfiltered - no picker selection - path).
     *
     * <p><b>{@link #tier} (set-recipe wave):</b> the OPTIONAL selection tier, reader-default 0,
     * LOWER runs first. The runnable scan stable-sorts candidate rows by effective tier and keeps
     * AUTHORED ORDER inside a tier, so a file authoring no Tier anywhere selects in pure authored
     * order exactly as before. Derived rows are stamped tier 1 by {@code StationRecipeDeriver}, so
     * a hand-authored default-0 row outranks derivation without any authoring; author an explicit
     * Tier to place a row on either side of the derived block.
     *
     * <p><b>{@link #isExactSet} (set-recipe wave):</b> an INDEPENDENT knob: when true, the row
     * matches only while the pile(s) its inputs draw from hold NOTHING beyond those inputs - the
     * "exactly these ingredients in the pot" recipe. Evaluated per drawn socket pile; material in
     * OTHER sockets never blocks. Only meaningful on a custody-routed action (a player's open
     * inventory is never an exact set); authoring exact-set rows BEFORE looser rows at the same
     * tier is the readable convention the validator nudges toward.
     */
    public static final class Conversion {
        @Nullable protected Ingredient[] input;
        @Nullable protected Ingredient[] output;
        @Nullable protected Long durationMs;
        @Nullable protected String category;
        @Nullable protected Integer tier;
        @Nullable protected Boolean isExactSet;
        @Nullable protected Doneness doneness;
        /** Engine-side mark (never authored/encoded): true on a {@code FromCrafting}-derived row. */
        transient boolean derived;
        /**
         * Engine-side mark (never authored/encoded): true on the ESSENCE-ONLY fallback row, the one
         * row shape allowed to carry no output at all - the piece is consumed and the action's
         * {@code Bonus} rolls are its whole payout.
         */
        transient boolean essenceOnly;
        /** Engine-side mark (never authored/encoded): true on either per-piece fallback row. */
        transient boolean fallback;

        public static final BuilderCodec<Conversion> CODEC = BuilderCodec.builder(Conversion.class, Conversion::new)
                .appendInherited(new KeyedCodec<>("Input", new ArrayCodec<>(Ingredient.CODEC, Ingredient[]::new), false),
                        (o, v) -> o.input = v, o -> o.input, (o, p) -> o.input = p.input)
                .documentation("The conversion inputs (native CraftingRecipe.Input shape): each an Ingredient, at most one of ItemId | ResourceTypeId | Tags (none = match any placed material). Every entry must be available for the cycle to run.").add()
                .appendInherited(new KeyedCodec<>("Output", new ArrayCodec<>(Ingredient.CODEC, Ingredient[]::new), false),
                        (o, v) -> o.output = v, o -> o.output, (o, p) -> o.output = p.output)
                .documentation("The conversion outputs (native CraftingRecipe.Output shape): each an exact-ItemId Ingredient. Every entry needs inventory room for the cycle to run.").add()
                .appendInherited(new KeyedCodec<>("DurationMs", Codec.LONG, false),
                        (o, v) -> o.durationMs = v, o -> o.durationMs, (o, p) -> o.durationMs = p.durationMs)
                .documentation("Optional per-conversion pace override in ms; highest precedence (> NativeTime > Work.CycleMs). Null = none.").add()
                .appendInherited(new KeyedCodec<>("Category", Codec.STRING, false),
                        (o, v) -> o.category = v, o -> o.category, (o, p) -> o.category = p.category)
                .documentation("Optional source-category tag the multi-output picker groups by; the deriver stamps it from the matched native recipe category (else bench id). Null = untagged.").add()
                .appendInherited(new KeyedCodec<>("Tier", Codec.INTEGER, false),
                        (o, v) -> o.tier = v, o -> o.tier, (o, p) -> o.tier = p.tier)
                .documentation("Selection tier: lower runs first, authored order breaks ties; defaults to 0. Derived rows run at tier 1, so an unauthored hand-written row already outranks them.").add()
                .appendInherited(new KeyedCodec<>("IsExactSet", Codec.BOOLEAN, false),
                        (o, v) -> o.isExactSet = v, o -> o.isExactSet, (o, p) -> o.isExactSet = p.isExactSet)
                .documentation("When true, the row matches only while the pile(s) its inputs draw from hold nothing beyond those inputs (per drawn socket; other sockets never block). Defaults to false. Author exact-set rows before looser rows at the same tier.").add()
                .appendInherited(new KeyedCodec<>("Doneness", Doneness.CODEC, false),
                        (o, v) -> o.doneness = v, o -> o.doneness, (o, p) -> o.doneness = p.doneness)
                .documentation("This row's own ready window; each leaf falls back to the Recipe-level Doneness default. Null = the recipe default whole.")
                .metadata(new UIEditorSectionStart("Doneness")).add()
                .build();

        /** Convenience for the classic one-in/one-out conversion. */
        @Nonnull
        public static Conversion of(@Nullable Ingredient input, @Nullable Ingredient output) {
            return of(input, output, null);
        }

        /** Convenience for the classic one-in/one-out conversion, with a pace override. */
        @Nonnull
        public static Conversion of(@Nullable Ingredient input, @Nullable Ingredient output,
                @Nullable Long durationMs) {
            return of(input, output, durationMs, null);
        }

        /** Convenience for the classic one-in/one-out conversion, with a pace override + category. */
        @Nonnull
        public static Conversion of(@Nullable Ingredient input, @Nullable Ingredient output,
                @Nullable Long durationMs, @Nullable String category) {
            return of(input == null ? null : new Ingredient[] {input},
                    output == null ? null : new Ingredient[] {output}, durationMs, category);
        }

        @Nonnull
        public static Conversion of(@Nullable Ingredient[] input, @Nullable Ingredient[] output,
                @Nullable Long durationMs, @Nullable String category) {
            Conversion c = new Conversion();
            c.input = input;
            c.output = output;
            c.durationMs = durationMs;
            c.category = category;
            return c;
        }

        /** The tier every {@code FromCrafting}-derived row runs at, so an unauthored (tier 0) hand-written row outranks derivation. */
        public static final int DERIVED_TIER = 1;

        /** The tier the crafting-share fallback row runs at: behind every authored and derived row. */
        public static final int CRAFTING_SHARE_TIER = 2;

        /** The tier the essence-only fallback row runs at: the last resort, behind everything else. */
        public static final int ESSENCE_ONLY_TIER = 3;

        /**
         * Deriver-only factory: a {@code FromCrafting}-derived row, stamped {@link #DERIVED_TIER}
         * and carrying the engine-side derived mark the picker reads. Content never authors this.
         */
        @Nonnull
        public static Conversion derivedRow(@Nullable Ingredient[] input, @Nullable Ingredient[] output,
                @Nullable Long durationMs, @Nullable String category) {
            Conversion c = of(input, output, durationMs, category);
            c.tier = DERIVED_TIER;
            c.derived = true;
            return c;
        }

        /**
         * Engine-only factory: the crafting-share fallback row for one placed piece, stamped
         * {@link #CRAFTING_SHARE_TIER}. Built per piece at selection time, never cached and never
         * authored.
         */
        @Nonnull
        public static Conversion craftingShareRow(@Nonnull Ingredient input, @Nonnull Ingredient[] output) {
            Conversion c = of(new Ingredient[] {input}, output, null, null);
            c.tier = CRAFTING_SHARE_TIER;
            c.fallback = true;
            return c;
        }

        /**
         * Engine-only factory: the essence-only fallback row for one placed piece, stamped
         * {@link #ESSENCE_ONLY_TIER} and carrying NO output - the one row shape
         * {@link #isComplete()} accepts without one. Built per piece at selection time.
         */
        @Nonnull
        public static Conversion essenceOnlyRow(@Nonnull Ingredient input) {
            Conversion c = of(new Ingredient[] {input}, new Ingredient[0], null, null);
            c.tier = ESSENCE_ONLY_TIER;
            c.essenceOnly = true;
            c.fallback = true;
            return c;
        }

        /** Every input this conversion consumes per cycle; null/empty = an incomplete conversion (skipped). */
        @Nullable
        public Ingredient[] getInput() {
            return input;
        }

        /** Every output this conversion yields per cycle; null/empty = an incomplete conversion (skipped). */
        @Nullable
        public Ingredient[] getOutput() {
            return output;
        }

        /**
         * The FIRST input, the one a single-material read (picker preview, custody acceptance,
         * validator label) speaks about; null when none is authored. A multi-input conversion still
         * consumes every entry - this is a display/matching convenience, never the consume path.
         */
        @Nullable
        public Ingredient primaryInput() {
            return input != null && input.length > 0 ? input[0] : null;
        }

        /**
         * The FIRST output, the one a single-item read (picker tab icon/cost line, bonus-copy
         * source, validator label) speaks about; null when none is authored.
         */
        @Nullable
        public Ingredient primaryOutput() {
            return output != null && output.length > 0 ? output[0] : null;
        }

        /**
         * True when the row can run: at least one input, and at least one output unless this is
         * the essence-only fallback row, the one shape that consumes without producing. An
         * incomplete conversion never runs.
         */
        public boolean isComplete() {
            return input != null && input.length > 0
                    && (essenceOnly || (output != null && output.length > 0));
        }

        /** The optional per-conversion pace override in ms (highest time precedence); null = none. */
        @Nullable
        public Long getDurationMs() {
            return durationMs;
        }

        /**
         * The optional source-category tag (selection wave, decision 56) the multi-output picker
         * groups conversions by; stamped by {@code StationRecipeDeriver} on derived conversions, or
         * hand-authored. Null = untagged.
         */
        @Nullable
        public String getCategory() {
            return category;
        }

        /** The authored selection tier (lower first), or null for the reader-default 0. */
        @Nullable
        public Integer getTier() {
            return tier;
        }

        /** {@link #getTier()}, reader-defaulted to 0 when unauthored. */
        public int effectiveTier() {
            return tier != null ? tier : 0;
        }

        /** The authored exact-set knob, or null for the reader-default false. */
        @Nullable
        public Boolean getIsExactSet() {
            return isExactSet;
        }

        /** {@link #getIsExactSet()}, reader-defaulted to false when unauthored. */
        public boolean effectiveIsExactSet() {
            return Boolean.TRUE.equals(isExactSet);
        }

        /**
         * This row's own ready window (per leaf; each unauthored leaf falls back to the
         * recipe-level default - fold through {@link Doneness#resolve}), or null for the recipe
         * default whole.
         */
        @Nullable
        public Doneness getDoneness() {
            return doneness;
        }

        /** True on a {@code FromCrafting}-derived row (engine mark, never authored). */
        public boolean isDerived() {
            return derived;
        }

        /** True on the essence-only fallback row (engine mark, never authored): consumed, nothing produced. */
        public boolean isEssenceOnly() {
            return essenceOnly;
        }

        /** True on either fallback row (the crafting share or the essence-only route); engine mark, never authored. */
        public boolean isFallback() {
            return fallback;
        }

        /** Copy-with: the same row carrying an explicit {@link #tier}; every other leaf and the derived mark are carried over. */
        @Nonnull
        public Conversion withTier(@Nullable Integer tier) {
            Conversion c = of(input, output, durationMs, category);
            c.tier = tier;
            c.isExactSet = isExactSet;
            c.doneness = doneness;
            c.derived = derived;
            c.essenceOnly = essenceOnly;
            c.fallback = fallback;
            return c;
        }

        /** Copy-with: the same row carrying an explicit {@link #isExactSet}; every other leaf and the derived mark are carried over. */
        @Nonnull
        public Conversion withExactSet(@Nullable Boolean isExactSet) {
            Conversion c = of(input, output, durationMs, category);
            c.tier = tier;
            c.isExactSet = isExactSet;
            c.doneness = doneness;
            c.derived = derived;
            c.essenceOnly = essenceOnly;
            c.fallback = fallback;
            return c;
        }

        /** Copy-with: the same row carrying an explicit {@link #doneness}; every other leaf and the derived mark are carried over. */
        @Nonnull
        public Conversion withDoneness(@Nullable Doneness doneness) {
            Conversion c = of(input, output, durationMs, category);
            c.tier = tier;
            c.isExactSet = isExactSet;
            c.doneness = doneness;
            c.derived = derived;
            c.essenceOnly = essenceOnly;
            c.fallback = fallback;
            return c;
        }
    }

    /**
     * The movement-hold layer: a short-TTL self-targeted {@code EntityEffect} re-applied every
     * heartbeat (decay-as-release). Reader defaults: {@code MovementLock} true, {@code EffectId}
     * {@code "RPG_Station_Hold"}, {@code InterruptOnDamage} true.
     *
     * <p>{@link #mount}: the mount knob family (design section 9.2, phase 2 leg D) - an
     * alternate hold strategy trading the packet-camera hunt for the engine's own native mount
     * mechanics. When {@link #mount} is authored, {@link #movementLock}/{@link #effectId} are
     * IGNORED for the BLOCK surface (the mount itself is the lock) but stay meaningful for the
     * ENTITY surface - see {@link Mount} for the full per-surface breakdown;
     * {@link #interruptOnDamage} stays live either way.
     */
    public static final class Hold {
        @Nullable protected Boolean movementLock;
        @Nullable protected String effectId;
        @Nullable protected Boolean interruptOnDamage;
        @Nullable protected Mount mount;

        public static final BuilderCodec<Hold> CODEC = BuilderCodec.builder(Hold.class, Hold::new)
                .appendInherited(new KeyedCodec<>("MovementLock", Codec.BOOLEAN, false),
                        (o, v) -> o.movementLock = v, o -> o.movementLock,
                        (o, p) -> o.movementLock = p.movementLock)
                .documentation("Whether the movement-lock effect applies while working. Reader-defaults to true. Ignored while a Block-surface Mount is active (the mount itself is the lock).").add()
                .appendInherited(new KeyedCodec<>("EffectId", Codec.STRING, false),
                        (o, v) -> o.effectId = v, o -> o.effectId, (o, p) -> o.effectId = p.effectId)
                .documentation("The native EntityEffect asset id re-applied every heartbeat under decay-as-release. Reader-defaults to 'RPG_Station_Hold'. A bare id, never a timed EffectRef - the hold's lifetime is engine-owned.").add()
                .appendInherited(new KeyedCodec<>("InterruptOnDamage", Codec.BOOLEAN, false),
                        (o, v) -> o.interruptOnDamage = v, o -> o.interruptOnDamage,
                        (o, p) -> o.interruptOnDamage = p.interruptOnDamage)
                .documentation("Whether taking damage stops the session. Reader-defaults to true.").add()
                .appendInherited(new KeyedCodec<>("Mount", Mount.CODEC, false),
                        (o, v) -> o.mount = v, o -> o.mount, (o, p) -> o.mount = p.mount)
                .documentation("The alternate mount-based hold strategy (Block seat or Entity standing mount); null = the default self-effect hold above.").add()
                .build();

        @Nonnull
        public static Hold of(@Nullable Boolean movementLock, @Nullable String effectId,
                @Nullable Boolean interruptOnDamage) {
            return of(movementLock, effectId, interruptOnDamage, null);
        }

        @Nonnull
        public static Hold of(@Nullable Boolean movementLock, @Nullable String effectId,
                @Nullable Boolean interruptOnDamage, @Nullable Mount mount) {
            Hold h = new Hold();
            h.movementLock = movementLock;
            h.effectId = effectId;
            h.interruptOnDamage = interruptOnDamage;
            h.mount = mount;
            return h;
        }

        @Nullable
        public Boolean getMovementLock() {
            return movementLock;
        }

        /**
         * The native {@code EntityEffect} asset id the movement hold applies. Deliberately a BARE
         * id, NOT the shared {@link EffectRef} {@code {Id, DurationMs?}} group every other effect
         * site uses: the hold's lifetime is ENGINE-OWNED, not authorable. It is re-applied on a
         * short fixed TTL every session heartbeat under an overwrite policy
         * ({@code station.StationHoldController}), so the hold decays on its own within seconds if
         * a teardown is ever missed. An authored per-station duration here would either be ignored
         * (a schema lie) or would defeat that decay-as-release safety net, so the leaf stays an id.
         */
        @Nullable
        public String getEffectId() {
            return effectId;
        }

        @Nullable
        public Boolean getInterruptOnDamage() {
            return interruptOnDamage;
        }

        @Nullable
        public Mount getMount() {
            return mount;
        }

        /**
         * The mount knob family (design section 9.2, phase 2 leg D). REPLACES the phase-1
         * {@code Hold.Seat.Enabled} flag (unreleased rename, no back-compat alias - the pack's
         * own copy of the sawmill moves in lockstep).
         *
         * <p><b>{@link #surface} is a UNION DISCRIMINATOR, not a mode</b> (critique m3's bless,
         * recorded here per the binding fix's "write the one-line rationale into the codec
         * javadoc and the router" instruction): {@code "Block"} and {@code "Entity"} route to two
         * STRUCTURALLY DIFFERENT engine mechanisms (native {@code BlockMountAPI.mountOnBlock} vs
         * a plugin-spawned anchor entity + a directly-attached {@code MountedComponent}), each
         * with its OWN sub-knob set and its own steering/drift risk profile - the same shape as
         * {@code EffectStep.Type}, never a bundled mode collapsing independent switches into one
         * enum. Absent {@link #surface} on an authored {@code Mount} group defaults to
         * {@code "Block"} (the phase-1 single-surface behavior, now expressed as this
         * discriminator's default arm rather than a separate boolean flag).
         *
         * <ul>
         *   <li><b>{@code "Block"}</b> - today's seat mount, UNCHANGED (the regression anchor):
         *   {@code station.StationMountController.mount} via native {@code BlockMountAPI}. The
         *   target block must author {@code BlockType.Seats[]}. {@link #entity} is not read.
         *   <li><b>{@code "Entity"}</b> - the STANDING work mount (design 9.2's "furniture /
         *   vehicle / mount that can show player NOT sitting"): {@code
         *   station.StationEntityMountController} spawns a minimal anchor entity at engage and
         *   attaches {@code MountedComponent.forEntity(anchorRef, attachmentOffset,
         *   MovementControllerType.Minecart)} to the player directly (no interaction chain - the plugin
         *   attaches it itself). Because this path never populates the client's
         *   {@code MountedUpdate.Block} field (that leaf is BlockMount-exclusive), the mount mine
         *   infers the player renders STANDING by construction - in-game-unverifiable from server
         *   source alone, the maintainer's phase-2 smoke item. See {@link Entity} for its
         *   sub-knobs.
         * </ul>
         */
        public static final class Mount {
            @Nullable protected String surface;
            @Nullable protected Entity entity;

            public static final BuilderCodec<Mount> CODEC = BuilderCodec.builder(Mount.class, Mount::new)
                    .appendInherited(new KeyedCodec<>("Surface", Codec.STRING, false),
                            (o, v) -> o.surface = v, o -> o.surface, (o, p) -> o.surface = p.surface)
                    .documentation("The mount mechanism union discriminator: 'Block' (native seat mount, default) or 'Entity' (standing work mount). Unrecognized values fall to Block with a validator warn.")
                    .metadata(new UIEditor(new UIEditor.Dropdown("rpgstations:mount-surface")))
                    .metadata(EditorSchema.defaultValue("Block")).add()
                    .appendInherited(new KeyedCodec<>("Entity", Entity.CODEC, false),
                            (o, v) -> o.entity = v, o -> o.entity, (o, p) -> o.entity = p.entity)
                    .documentation("The standing work mount's sub-knobs; read only when Surface is 'Entity' (a validator warns if authored under 'Block').").add()
                    .build();

            @Nonnull
            public static Mount of(@Nullable String surface, @Nullable Entity entity) {
                Mount m = new Mount();
                m.surface = surface;
                m.entity = entity;
                return m;
            }

            @Nullable
            public String getSurface() {
                return surface;
            }

            @Nullable
            public Entity getEntity() {
                return entity;
            }

            /**
             * True when {@link #surface} is {@code "Entity"} (trimmed, case-insensitive);
             * everything else (null, blank, {@code "Block"}, or an unrecognized value - the
             * validator warns on the last case, never blocks) resolves to the Block route.
             */
            public boolean isEntitySurface() {
                return surface != null && "Entity".equalsIgnoreCase(surface.trim());
            }

            /**
             * The standing work mount's own sub-knobs (design 9.2); read ONLY when
             * {@link Mount#isEntitySurface()} - authoring this group under a Block surface is a
             * validator warning ({@code MOUNT_ENTITY_GROUP_IGNORED}), never an error.
             */
            public static final class Entity {
                @Nullable protected Vec3 offset;
                @Nullable protected Boolean dismountOnMove;
                @Nullable protected String visibleAnchorItemId;

                public static final BuilderCodec<Entity> CODEC = BuilderCodec.builder(Entity.class, Entity::new)
                        .appendInherited(new KeyedCodec<>("Offset", Vec3.CODEC, false),
                                (o, v) -> o.offset = v, o -> o.offset, (o, p) -> o.offset = p.offset)
                        .documentation("The mount attachment offset from the anchor entity, in blocks (X right, Y up, Z forward).").add()
                        .appendInherited(new KeyedCodec<>("DismountOnMove", Codec.BOOLEAN, false),
                                (o, v) -> o.dismountOnMove = v, o -> o.dismountOnMove,
                                (o, p) -> o.dismountOnMove = p.dismountOnMove)
                        .documentation("Whether a heartbeat walk-off check dismounts the player (no native auto-dismount for this route). Reader-defaults to true; false = hard-lock until crouch/re-press.").add()
                        .appendInherited(new KeyedCodec<>("VisibleAnchorItemId", Codec.STRING, false),
                                (o, v) -> o.visibleAnchorItemId = v, o -> o.visibleAnchorItemId,
                                (o, p) -> o.visibleAnchorItemId = p.visibleAnchorItemId)
                        .documentation("Diagnostic/authoring aid: an item id the invisible anchor renders as a dropped-item-style prop, so its position is visible in-game. Null = no visual (the shipped default).").add()
                        .build();

                @Nonnull
                public static Entity of(@Nullable Vec3 offset, @Nullable Boolean dismountOnMove) {
                    return of(offset, dismountOnMove, null);
                }

                @Nonnull
                public static Entity of(@Nullable Vec3 offset, @Nullable Boolean dismountOnMove,
                        @Nullable String visibleAnchorItemId) {
                    Entity e = new Entity();
                    e.offset = offset;
                    e.dismountOnMove = dismountOnMove;
                    e.visibleAnchorItemId = visibleAnchorItemId;
                    return e;
                }

                /**
                 * The attachment-offset knob, as the shared {@link Vec3} group. The
                 * {@code MountedComponent} entity-mount constructor's matching parameter is a
                 * {@code Rotation3f}, NOT a {@code Vector3f}, despite reading like a plain
                 * positional offset (a native mislabeling - {@code attachmentOffset} is used as a
                 * spatial XYZ offset for entity mounts, never as an actual rotation). The
                 * conversion happens explicitly at the ONE ECS call site,
                 * {@code station.StationEntityMountController.attach} - see that class's javadoc.
                 */
                @Nullable
                public Vec3 getOffset() {
                    return offset;
                }

                @Nullable
                public Boolean getDismountOnMove() {
                    return dismountOnMove;
                }

                /**
                 * DIAGNOSTIC/authoring aid (decision 62's confirm kit): when set, the invisible
                 * mount anchor entity also renders this item id as a dropped-item-style prop, so
                 * the anchor's position is visible in-game. A WORKING Entity mount is otherwise
                 * deliberately invisible (the mount is a positioning/input-lock primitive; real
                 * station visuals come from Camera/Animation/Puppet authoring). Null = no visual,
                 * the shipped default.
                 */
                @Nullable
                public String getVisibleAnchorItemId() {
                    return visibleAnchorItemId;
                }

                /**
                 * {@link #dismountOnMove}, reader-defaulted to {@code true} when null: the
                 * heartbeat implements a walk-off check (no native auto-dismount exists for the
                 * entity-mount controller). {@code false} = hard-lock until crouch/re-press (the
                 * enchanting-circle look).
                 */
                public boolean effectiveDismountOnMove() {
                    return dismountOnMove == null || dismountOnMove;
                }
            }
        }
    }

    /**
     * The held-tool gate: the player must be HOLDING a matching tool to start (and keep)
     * working. Three optional NATIVE match routes; match = ANY route satisfied.
     *
     * <p>{@link Durability#minStartPercent} is a SEPARATE, orthogonal condition layered on top of the
     * identity routes: which tool, and how worn it may be, are two independent questions. It lives
     * inside {@link Durability} because it is a wear number, beside the two wear drains.
     */
    public static final class Tool {
        @Nullable protected Map<String, String[]> tags;
        @Nullable protected Gather gather;
        @Nullable protected String[] ids;
        @Nullable protected Durability durability;

        public static final BuilderCodec<Tool> CODEC = BuilderCodec.builder(Tool.class, Tool::new)
                .appendInherited(new KeyedCodec<>("Tags", TagMatch.CODEC, false),
                        (o, v) -> o.tags = v, o -> o.tags, (o, p) -> o.tags = p.tags)
                .documentation("Native tag family match (e.g. {\"Family\":[\"Dagger\"]}): matches ANY-of the values per key against the held Item's raw tags.").add()
                .appendInherited(new KeyedCodec<>("Gather", Gather.CODEC, false),
                        (o, v) -> o.gather = v, o -> o.gather, (o, p) -> o.gather = p.gather)
                .documentation("The functional gather-power match route: a native GatherType plus a minimum power floor.").add()
                .appendInherited(new KeyedCodec<>("Ids", new ArrayCodec<>(Codec.STRING, String[]::new), false),
                        (o, v) -> o.ids = v, o -> o.ids, (o, p) -> o.ids = p.ids)
                .documentation("The FALLBACK exact/underscore-segment item id match route, for modded tools with no matching tag or gather spec.").add()
                .appendInherited(new KeyedCodec<>("Durability", Durability.CODEC, false),
                        (o, v) -> o.durability = v, o -> o.durability, (o, p) -> o.durability = p.durability)
                .documentation("Opt-in held-tool wear: the per-swing and/or per-cycle drain plus the minimum-durability start gate; null = no wear handling at all.").add()
                .build();

        @Nonnull
        public static Tool of(@Nullable Map<String, String[]> tags, @Nullable Gather gather,
                @Nullable String[] ids) {
            return of(tags, gather, ids, null);
        }

        @Nonnull
        public static Tool of(@Nullable Map<String, String[]> tags, @Nullable Gather gather,
                @Nullable String[] ids, @Nullable Durability durability) {
            Tool t = new Tool();
            t.tags = tags;
            t.gather = gather;
            t.ids = ids;
            t.durability = durability;
            return t;
        }

        @Nullable
        public Map<String, String[]> getTags() {
            return tags;
        }

        @Nullable
        public Gather getGather() {
            return gather;
        }

        @Nullable
        public String[] getIds() {
            return ids;
        }

        @Nullable
        public Durability getDurability() {
            return durability;
        }

        /**
         * The minimum held-tool durability PERCENT (0-100) required to start a session
         * ({@code Tool.Durability.MinStartPercent}); null (or a non-positive value) = no wear gate.
         */
        @Nullable
        public Double getMinStartPercent() {
            return durability != null ? durability.getMinStartPercent() : null;
        }

        /** True when a wear gate is authored and live (a positive percent). */
        public boolean hasDurabilityGate() {
            Double min = getMinStartPercent();
            return min != null && min > 0;
        }

        /** The functional gather route: a {@code GatherType} plus a {@code MinPower} floor. */
        public static final class Gather {
            @Nullable protected String gatherType;
            @Nullable protected Double minPower;

            public static final BuilderCodec<Gather> CODEC = BuilderCodec.builder(Gather.class, Gather::new)
                    .appendInherited(new KeyedCodec<>("GatherType", Codec.STRING, false),
                            (o, v) -> o.gatherType = v, o -> o.gatherType, (o, p) -> o.gatherType = p.gatherType)
                    .documentation("The native GatherType id the held tool's ItemToolSpec must report.").add()
                    .appendInherited(new KeyedCodec<>("MinPower", Codec.DOUBLE, false),
                            (o, v) -> o.minPower = v, o -> o.minPower, (o, p) -> o.minPower = p.minPower)
                    .documentation("The minimum ItemToolSpec power the held tool must report for this GatherType.")
                    .addValidator(CodecWarnValidators.positive("Tool.Gather.MinPower should be positive.")).add()
                    .build();

            @Nonnull
            public static Gather of(@Nullable String gatherType, @Nullable Double minPower) {
                Gather g = new Gather();
                g.gatherType = gatherType;
                g.minPower = minPower;
                return g;
            }

            @Nullable
            public String getGatherType() {
                return gatherType;
            }

            @Nullable
            public Double getMinPower() {
                return minPower;
            }
        }

        /**
         * Opt-in held-tool WEAR: the two drains ({@link #perSwing}/{@link #perCycle}) plus the
         * start-gate floor ({@link #minStartPercent}). Every leaf defaults OFF and each is
         * independent - any combination may be authored.
         */
        public static final class Durability {
            @Nullable protected Integer perSwing;
            @Nullable protected Integer perCycle;
            @Nullable protected Double minStartPercent;
            @Nullable protected ContributionScale ladder;

            public static final BuilderCodec<Durability> CODEC = BuilderCodec.builder(Durability.class, Durability::new)
                    .appendInherited(new KeyedCodec<>("PerSwing", Codec.INTEGER, false),
                            (o, v) -> o.perSwing = v, o -> o.perSwing, (o, p) -> o.perSwing = p.perSwing)
                    .documentation("Durability points drained from the held tool per swing cue. Reader-defaults to 0 (off).")
                    .addValidator(CodecWarnValidators.nonNegative("Tool.Durability.PerSwing should not be negative.")).add()
                    .appendInherited(new KeyedCodec<>("PerCycle", Codec.INTEGER, false),
                            (o, v) -> o.perCycle = v, o -> o.perCycle, (o, p) -> o.perCycle = p.perCycle)
                    .documentation("Durability points drained from the held tool per completed cycle. Reader-defaults to 0 (off).")
                    .addValidator(CodecWarnValidators.nonNegative("Tool.Durability.PerCycle should not be negative.")).add()
                    .appendInherited(new KeyedCodec<>("MinStartPercent", Codec.DOUBLE, false),
                            (o, v) -> o.minStartPercent = v, o -> o.minStartPercent,
                            (o, p) -> o.minStartPercent = p.minStartPercent)
                    .documentation("Minimum held-tool durability (0-100) required to START working; null = no wear gate. The name states the semantics: it is checked at engage only, so a session already running is never cut short by wear.").add()
                    .appendInherited(new KeyedCodec<>("Ladder", ContributionScale.CODEC, false),
                            (o, v) -> o.ladder = v, o -> o.ladder, (o, p) -> o.ladder = p.ladder)
                    .documentation("A ladder read of the worker (Factors summed, the highest reached Floor's Scale) that MULTIPLIES both drains: read at engage and again every completed cycle, so a worker it names wears the tool faster or slower. A fractional drain pays its whole part every time and the fraction as the chance of one point more (1.5 is one point, and a second half the time). No floor reached = the authored drains.").add()
                    .build();

            @Nonnull
            public static Durability of(@Nullable Integer perSwing, @Nullable Integer perCycle) {
                return of(perSwing, perCycle, null);
            }

            @Nonnull
            public static Durability of(@Nullable Integer perSwing, @Nullable Integer perCycle,
                    @Nullable Double minStartPercent) {
                return of(perSwing, perCycle, minStartPercent, null);
            }

            /** Every leaf at once: the shape an extension's per-leaf overlay builds. */
            @Nonnull
            public static Durability of(@Nullable Integer perSwing, @Nullable Integer perCycle,
                    @Nullable Double minStartPercent, @Nullable ContributionScale ladder) {
                Durability d = new Durability();
                d.perSwing = perSwing;
                d.perCycle = perCycle;
                d.minStartPercent = minStartPercent;
                d.ladder = ladder;
                return d;
            }

            /** The per-worker multiplier on both drains; null = the authored drains for everyone. */
            @Nullable
            public ContributionScale getLadder() {
                return ladder;
            }

            @Nullable
            public Integer getPerSwing() {
                return perSwing;
            }

            @Nullable
            public Integer getPerCycle() {
                return perCycle;
            }

            /**
             * The minimum held-tool durability PERCENT (0-100) required to start a session; null (or a
             * non-positive value) = no wear gate. A tool that tracks no durability at all always
             * passes. Deliberately an ENGAGE-time gate only: the per-heartbeat tool re-check stays
             * about tool IDENTITY, so wearing a tool down mid-session ends the session at breakage
             * ({@code TOOL_BROKEN}), never at this threshold.
             */
            @Nullable
            public Double getMinStartPercent() {
                return minStartPercent;
            }
        }
    }

    /**
     * Camera pull while working - three independent knobs, no mode: {@link #enabled} (is there a pull
     * at all), {@link #locked} (may the player still rotate it), and {@link #recipe} (which
     * fixed-look preset, if any).
     */
    public static final class Camera {
        @Nullable protected Boolean enabled;
        @Nullable protected Boolean locked;
        @Nullable protected String recipe;

        public static final BuilderCodec<Camera> CODEC = BuilderCodec.builder(Camera.class, Camera::new)
                .appendInherited(new KeyedCodec<>("Enabled", Codec.BOOLEAN, false),
                        (o, v) -> o.enabled = v, o -> o.enabled, (o, p) -> o.enabled = p.enabled)
                .documentation("Whether the third-person camera pull applies at all. Reader-defaults to true when this group is authored; a MOUNTED station with no Camera group authored gets no pull.").add()
                .appendInherited(new KeyedCodec<>("Locked", Codec.BOOLEAN, false),
                        (o, v) -> o.locked = v, o -> o.locked, (o, p) -> o.locked = p.locked)
                .documentation("Whether the third-person camera is locked in place while working (blocks player-driven camera rotation). Reader-defaults to true.").add()
                .appendInherited(new KeyedCodec<>("Recipe", Codec.STRING, false),
                        (o, v) -> o.recipe = v, o -> o.recipe,
                        (o, p) -> o.recipe = p.recipe)
                .documentation("The fixed-look camera preset id (the exact ServerCameraSettings field combination). Authoring it at all applies the fixed look, in which mouse-driven spin is fully frozen rather than merely locked; null = no fixed look, just the plain pull.")
                .metadata(new UIEditor(new UIEditor.Dropdown("rpgstations:camera-presets"))).add()
                .build();

        @Nonnull
        public static Camera of(@Nullable Boolean enabled, @Nullable Boolean locked) {
            return of(enabled, locked, null);
        }

        @Nonnull
        public static Camera of(@Nullable Boolean enabled, @Nullable Boolean locked, @Nullable String recipe) {
            Camera c = new Camera();
            c.enabled = enabled;
            c.locked = locked;
            c.recipe = recipe;
            return c;
        }

        /** Whether the camera pull applies; null = the reader default {@code true} for an authored group. */
        @Nullable
        public Boolean getEnabled() {
            return enabled;
        }

        /** {@link #enabled}, reader-defaulted to {@code true} when null (an authored group means on). */
        public boolean effectiveEnabled() {
            return enabled == null || enabled;
        }

        @Nullable
        public Boolean getLocked() {
            return locked;
        }

        /**
         * The fixed-look camera preset id ({@code station.StationCameraPreset}). Authored at all =
         * the fixed-look camera applies; null = no fixed look.
         */
        @Nullable
        public String getRecipe() {
            return recipe;
        }

        /** True when a fixed-look preset is authored (a non-blank {@link #recipe}). */
        public boolean hasRecipe() {
            return recipe != null && !recipe.isBlank();
        }
    }

    /**
     * The work animation: a registered {@code EmoteAsset} id, plus the optional per-swing
     * cadence layer. The work emote must NOT loop client-side; the engine re-fires the clip
     * as a one-shot on every swing tick.
     */
    public static final class Animation {
        @Nullable protected String emoteId;
        @Nullable protected Swing swing;
        @Nullable protected String actionClip;

        public static final BuilderCodec<Animation> CODEC = BuilderCodec.builder(Animation.class, Animation::new)
                .appendInherited(new KeyedCodec<>("EmoteId", Codec.STRING, false),
                        (o, v) -> o.emoteId = v, o -> o.emoteId, (o, p) -> o.emoteId = p.emoteId)
                .documentation("The registered EmoteAsset id looped while working; null = no work animation played.").add()
                .appendInherited(new KeyedCodec<>("Swing", Swing.CODEC, false),
                        (o, v) -> o.swing = v, o -> o.swing, (o, p) -> o.swing = p.swing)
                .documentation("The optional per-swing CADENCE layer (how often the work animation re-fires); null = no swing layer. What a swing sounds and looks like is the Moments 'swing' entry, not this group.").add()
                .appendInherited(new KeyedCodec<>("ActionClip", Codec.STRING, false),
                        (o, v) -> o.actionClip = v, o -> o.actionClip, (o, p) -> o.actionClip = p.actionClip)
                .documentation("The Action-slot clip id for a SEAT-MODE swing (plays against the held item's own ItemPlayerAnimations set). Null/blank falls to the 'Chop' default.").add()
                .build();

        @Nonnull
        public static Animation of(@Nullable String emoteId) {
            return of(emoteId, null);
        }

        @Nonnull
        public static Animation of(@Nullable String emoteId, @Nullable Swing swing) {
            return of(emoteId, swing, null);
        }

        @Nonnull
        public static Animation of(@Nullable String emoteId, @Nullable Swing swing, @Nullable String actionClip) {
            Animation a = new Animation();
            a.emoteId = emoteId;
            a.swing = swing;
            a.actionClip = actionClip;
            return a;
        }

        @Nullable
        public String getEmoteId() {
            return emoteId;
        }

        @Nullable
        public Swing getSwing() {
            return swing;
        }

        /**
         * Optional Action-slot clip id override for a SEAT-MODE station's per-swing cue (the
         * seated-worker swing fix): fires on {@code AnimationSlot.Action} against the held
         * item's OWN {@code ItemPlayerAnimations} clip set instead of the {@link #emoteId} on
         * the {@code Emote} slot. Null/blank resolves to {@code StationHoldController
         * .DEFAULT_ACTION_CLIP} ({@code "Chop"}, the Hatchet family clip) at swing time.
         */
        @Nullable
        public String getActionClip() {
            return actionClip;
        }

        /**
         * Per-swing CADENCE: how often the work animation re-fires while WORKING. Omit the group
         * and there is no swing layer at all.
         *
         * <p>This group is pure timing. What a swing SOUNDS and LOOKS like is authored beside every
         * other cue, as the action's {@code Moments} entry keyed {@code "Swing"} - and the strike
         * landing a beat later is the {@code "Impact"} entry, whose own
         * {@code Presentation.DelayMs} is what makes it late. Keeping the cadence here and the cues
         * there is what lets a flair re-skin or re-time either moment on its own.
         */
        public static final class Swing {
            @Nullable protected Long intervalMs;

            public static final BuilderCodec<Swing> CODEC = BuilderCodec.builder(Swing.class, Swing::new)
                    .appendInherited(new KeyedCodec<>("IntervalMs", Codec.LONG, false),
                            (o, v) -> o.intervalMs = v, o -> o.intervalMs, (o, p) -> o.intervalMs = p.intervalMs)
                    .documentation("Milliseconds between swings while working; a non-looping EmoteId needs this authored or the work animation never re-fires. Each swing also fires the Moments 'swing' and 'impact' entries.")
                    .addValidator(CodecWarnValidators.positive("Animation.Swing.IntervalMs should be positive.")).add()
                    .build();

            @Nonnull
            public static Swing of(@Nullable Long intervalMs) {
                Swing s = new Swing();
                s.intervalMs = intervalMs;
                return s;
            }

            @Nullable
            public Long getIntervalMs() {
                return intervalMs;
            }
        }
    }

    /**
     * One NAMED cosmetic flair layer: a grantor (any run-a-command reward system) unlocks a
     * flair id for a player, and {@code StationFlairs.effective} overlays its non-null leaves
     * onto the station's base moment presentation, per LEAF, per MOMENT ID.
     *
     * <p><b>Leg F (design section 9.6):</b> the old fixed {@code Swing}/{@code Cycle}/
     * {@code RareFind}/{@code Completion} leaves are REPLACED by an open {@link #moments} map
     * keyed by an arbitrary STRING moment id (engine-emitted well-known ids
     * {@code Cycle}/{@code Swing}/{@code Impact}/{@code Rare_Find}/{@code Completion}, plus a
     * per-step {@code Step:<ActionId>:<StepId>} - see {@code station.StationFlairs}'s constants)
     * - unreleased, no back-compat alias, the same shape a standalone {@link FlairAsset} uses for
     * its own {@code Moments} leaf (shared vocabulary, one flair-content shape whether authored
     * inline or in a separate file).
     */
    public static final class Flair {
        @Nullable protected Map<String, Presentation> moments;

        public static final BuilderCodec<Flair> CODEC = BuilderCodec.builder(Flair.class, Flair::new)
                .appendInherited(new KeyedCodec<>("Moments",
                                new InheritMapCodec<>(Presentation.CODEC, LinkedHashMap::new), false),
                        (o, v) -> o.moments = v, o -> o.moments, (o, p) -> o.moments = p.moments)
                .documentation("An open moment id (Cycle/Swing/Impact/Rare_Find/Completion/Ready/Overdone, Refused or Refused:<Reason>, a Cue:<Your_Name>, or Step:<ActionId>:<StepId>; written Is_Like_This, matched case-insensitively) to a Presentation overlay; each authored leaf overlays the base moment's own leaves, per moment id. Under native Parent the map merges PER MOMENT ID, so a child re-skinning one moment inherits every other moment the base authored.").add()
                .build();

        @Nonnull
        public static Flair of(@Nullable Map<String, Presentation> moments) {
            Flair f = new Flair();
            f.moments = moments;
            return f;
        }

        /** Moment id ({@code Cycle}/{@code Swing}/.../{@code Step:<ActionId>:<StepId>}) -> Presentation. */
        @Nullable
        public Map<String, Presentation> getMoments() {
            return moments;
        }
    }
}
