package com.ziggfreed.rpgstations.asset;

import java.util.Locale;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.codecs.array.ArrayCodec;
import com.ziggfreed.common.factor.FactorFormula;

/**
 * A station's PAGE: the readout a worker opens at a station with an empty hand and a crouched press. It is a list of
 * {@link Section}s an extension adds ({@code ExtensionAsset.Page}, Action target), each shown only to a worker its own
 * {@code Requires} lets in, so a technique, a rank or a permission opens a section with no code. A section may carry
 * either or both of two groups:
 * <ul>
 *   <li>{@link Odds}: what the next ritual or cycle here can pay THIS worker for the piece on the station, read from
 *       the tables the action rolls through the same functions a pass rolls with, so the page can never disagree with
 *       the roll.</li>
 *   <li>{@link Log}: the worker's last finds at stations that share the section's id, kept with the worker.</li>
 * </ul>
 * Every section's words are keys of this mod's language file the authoring pack ships (the prefix {@code rpgstations.}
 * is added), so a pack words its own page.
 */
public final class StationPage {

    @Nullable protected Section[] sections;

    public static final BuilderCodec<StationPage> CODEC = BuilderCodec.builder(StationPage.class, StationPage::new)
            .appendInherited(new KeyedCodec<>("Sections", new ArrayCodec<>(Section.CODEC, Section[]::new), false),
                    (o, v) -> o.sections = v, o -> o.sections, (o, p) -> o.sections = p.sections)
            .documentation("The page's sections, in the order they show. Extensions appended later add theirs after; a section whose Id an earlier one already took is skipped. A section a worker's own Requires refuses is not shown, and a page with no section shown opens nothing.")
            .add()
            .build();

    @Nonnull
    public static StationPage of(@Nullable Section... sections) {
        StationPage p = new StationPage();
        p.sections = sections;
        return p;
    }

    @Nullable
    public Section[] getSections() {
        return sections;
    }

    /** One section of a page. */
    public static final class Section {

        @Nullable protected String id;
        @Nullable protected String titleKey;
        @Nullable protected Requires requires;
        @Nullable protected Odds odds;
        @Nullable protected Log log;

        public static final BuilderCodec<Section> CODEC = BuilderCodec.builder(Section.class, Section::new)
                .appendInherited(new KeyedCodec<>("Id", Codec.STRING, false),
                        (o, v) -> o.id = v, o -> o.id, (o, p) -> o.id = p.id)
                .documentation("The section's id, written Is_Like_This and matched without regard to case. A Log section keeps its worker's finds under this id, so two stations that name the same Id share one log, and the id stays the same once players hold finds under it.")
                .add()
                .appendInherited(new KeyedCodec<>("TitleKey", Codec.STRING, false),
                        (o, v) -> o.titleKey = v, o -> o.titleKey, (o, p) -> o.titleKey = p.titleKey)
                .documentation("The section's heading, a key of rpgstations.lang without the rpgstations. prefix, shipped by the pack that authors the section. Absent: no heading.")
                .add()
                .appendInherited(new KeyedCodec<>("Requires", Requires.CODEC, false),
                        (o, v) -> o.requires = v, o -> o.requires, (o, p) -> o.requires = p.requires)
                .documentation("Who sees this section: the shared Requires block (a technique's rank on a worker's record, a permission), asked of the worker who opens the page. Absent: every worker.")
                .add()
                .appendInherited(new KeyedCodec<>("Odds", Odds.CODEC, false),
                        (o, v) -> o.odds = v, o -> o.odds, (o, p) -> o.odds = p.odds)
                .documentation("Shows what the next pass of the action's tables can pay this worker for the piece on the station.")
                .add()
                .appendInherited(new KeyedCodec<>("Log", Log.CODEC, false),
                        (o, v) -> o.log = v, o -> o.log, (o, p) -> o.log = p.log)
                .documentation("Shows, and keeps, this worker's last finds under this section's Id.")
                .add()
                .build();

        @Nonnull
        public static Section of(@Nullable String id, @Nullable String titleKey, @Nullable Requires requires,
                @Nullable Odds odds, @Nullable Log log) {
            Section s = new Section();
            s.id = id;
            s.titleKey = titleKey;
            s.requires = requires;
            s.odds = odds;
            s.log = log;
            return s;
        }

        @Nullable
        public String getId() {
            return id;
        }

        /** The id folded for matching and for the saved log's key; empty when none is authored. */
        @Nonnull
        public String key() {
            return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
        }

        @Nullable
        public String getTitleKey() {
            return titleKey;
        }

        @Nullable
        public Requires getRequires() {
            return requires;
        }

        @Nullable
        public Odds getOdds() {
            return odds;
        }

        @Nullable
        public Log getLog() {
            return log;
        }
    }

    /** The odds group of a section. */
    public static final class Odds {

        /** The trigger a roll answers when none is authored: a station pass asks {@code Cycle}. */
        public static final String DEFAULT_TRIGGER = "Cycle";

        @Nullable protected String[] items;
        @Nullable protected String trigger;
        @Nullable protected NextFloor nextFloor;

        public static final BuilderCodec<Odds> CODEC = BuilderCodec.builder(Odds.class, Odds::new)
                .appendInherited(new KeyedCodec<>("Items", new ArrayCodec<>(Codec.STRING, String[]::new), false),
                        (o, v) -> o.items = v, o -> o.items, (o, p) -> o.items = p.items)
                .documentation("The item ids to show a line for, in this order. A line shows what the next pass can pay of that item (its least and most, and the chance it pays any at all). An item the tables cannot pay for this worker and piece shows no line. Absent: a line for every item the tables could pay.")
                .add()
                .appendInherited(new KeyedCodec<>("Trigger", Codec.STRING, false),
                        (o, v) -> o.trigger = v, o -> o.trigger, (o, p) -> o.trigger = p.trigger)
                .documentation("The trigger of the pass to read, Cycle (every cycle) or Completion (once, at the end). Absent: Cycle, the pass that also draws the tables' pools.")
                .add()
                .appendInherited(new KeyedCodec<>("NextFloor", NextFloor.CODEC, false),
                        (o, v) -> o.nextFloor = v, o -> o.nextFloor, (o, p) -> o.nextFloor = p.nextFloor)
                .documentation("Adds a line telling what the worker's reading of one factor must reach for the next step of a ladder in the tables to pay.")
                .add()
                .build();

        @Nonnull
        public static Odds of(@Nullable String[] items, @Nullable String trigger, @Nullable NextFloor nextFloor) {
            Odds o = new Odds();
            o.items = items;
            o.trigger = trigger;
            o.nextFloor = nextFloor;
            return o;
        }

        @Nullable
        public String[] getItems() {
            return items;
        }

        /** {@link #trigger}, reader-defaulted to {@link #DEFAULT_TRIGGER}. */
        @Nonnull
        public String effectiveTrigger() {
            return trigger == null || trigger.isBlank() ? DEFAULT_TRIGGER : trigger.trim();
        }

        @Nullable
        public NextFloor getNextFloor() {
            return nextFloor;
        }
    }

    /** The next-step line of an odds group. */
    public static final class NextFloor {

        @Nullable protected String factor;
        @Nullable protected String param;
        @Nullable protected String labelKey;
        @Nullable protected Requires requires;

        public static final BuilderCodec<NextFloor> CODEC = BuilderCodec.builder(NextFloor.class, NextFloor::new)
                .appendInherited(new KeyedCodec<>("Factor", Codec.STRING, false),
                        (o, v) -> o.factor = v, o -> o.factor, (o, p) -> o.factor = p.factor)
                .documentation("The factor id whose reading the ladders step on (such as hytale:stat).")
                .add()
                .appendInherited(new KeyedCodec<>("Param", Codec.STRING, false),
                        (o, v) -> o.param = v, o -> o.param, (o, p) -> o.param = p.param)
                .documentation("The factor's param (such as a stat id).")
                .add()
                .appendInherited(new KeyedCodec<>("LabelKey", Codec.STRING, false),
                        (o, v) -> o.labelKey = v, o -> o.labelKey, (o, p) -> o.labelKey = p.labelKey)
                .documentation("What the reading is called, a key of rpgstations.lang without the rpgstations. prefix whose value takes the number needed as {0} and the worker's own reading as {1}. Absent: the line is not shown.")
                .add()
                .appendInherited(new KeyedCodec<>("Requires", Requires.CODEC, false),
                        (o, v) -> o.requires = v, o -> o.requires, (o, p) -> o.requires = p.requires)
                .documentation("Who sees this line, on top of the section's own Requires (a higher rank of the technique that opens the section). Absent: everyone who sees the section.")
                .add()
                .build();

        @Nonnull
        public static NextFloor of(@Nullable String factor, @Nullable String param, @Nullable String labelKey,
                @Nullable Requires requires) {
            NextFloor n = new NextFloor();
            n.factor = factor;
            n.param = param;
            n.labelKey = labelKey;
            n.requires = requires;
            return n;
        }

        @Nullable
        public String getFactor() {
            return factor;
        }

        @Nullable
        public String getParam() {
            return param;
        }

        @Nullable
        public String getLabelKey() {
            return labelKey;
        }

        @Nullable
        public Requires getRequires() {
            return requires;
        }
    }

    /** The finds-log group of a section. */
    public static final class Log {

        @Nullable protected FactorFormula show;

        public static final BuilderCodec<Log> CODEC = BuilderCodec.builder(Log.class, Log::new)
                .appendInherited(new KeyedCodec<>("Show", FactorFormula.codec(AssetEditorDataSets.FACTORS), false),
                        (o, v) -> o.show = v, o -> o.show, (o, p) -> o.show = p.show)
                .documentation("How many of the worker's last finds the page lists, a formula read for the worker (Base plus weighted Factors, held in its Clamp and rounded). Never more than the server keeps (Page.LogKeep in the settings). Absent: every find the server keeps.")
                .add()
                .build();

        @Nonnull
        public static Log of(@Nullable FactorFormula show) {
            Log l = new Log();
            l.show = show;
            return l;
        }

        @Nullable
        public FactorFormula getShow() {
            return show == null || show.isEmpty() ? null : show;
        }
    }
}
