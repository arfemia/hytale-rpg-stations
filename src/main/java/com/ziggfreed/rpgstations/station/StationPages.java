package com.ziggfreed.rpgstations.station;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.server.core.Message;
import com.ziggfreed.common.factor.FactorFormula;
import com.ziggfreed.common.i18n.NativeNames;
import com.ziggfreed.common.loot.FactorGate;
import com.ziggfreed.common.loot.FactorLookup;
import com.ziggfreed.common.loot.LootEngine;
import com.ziggfreed.common.loot.reward.LootOutlook;
import com.ziggfreed.common.progress.gate.GateSpec;
import com.ziggfreed.rpgstations.asset.StationPage;
import com.ziggfreed.rpgstations.i18n.RpgMsg;
import com.ziggfreed.rpgstations.loot.StationLootEngine;
import com.ziggfreed.rpgstations.station.StationFindsComponent.Find;

/**
 * Reads a station page: which sections a worker holds, and the lines each one shows. The odds lines come from
 * {@link LootOutlook}, the library's reading of the tables through the functions a pass rolls with; the log lines from
 * the worker's saved {@link StationFindsComponent}. Pure over its inputs apart from the language keys it names, so
 * the page ({@code pages.RpgStationPage}) only paints what this returns.
 */
public final class StationPages {

    /** One section as shown: its heading (null for none) and its lines, in order. */
    public record SectionView(@Nullable Message title, @Nonnull List<Message> lines) {
    }

    /** Below this chance (in percent) a line says "under 0.1%" rather than round to a number that is not true. */
    static final double MIN_SHOWN_PERCENT = 0.05;

    private StationPages() {
    }

    /** The sections of {@code sections} whose {@code Requires} lets the moment's worker in, in order. */
    @Nonnull
    public static List<StationPage.Section> visible(@Nonnull List<StationPage.Section> sections,
            @Nonnull FactorLookup lookup) {
        List<StationPage.Section> out = new ArrayList<>();
        for (StationPage.Section section : sections) {
            if (passes(section.getRequires(), lookup)) {
                out.add(section);
            }
        }
        return out;
    }

    /** Whether {@code requires} (null passes) lets the moment's worker in, asked as a loot table's own gate is. */
    public static boolean passes(@Nullable GateSpec requires, @Nonnull FactorLookup lookup) {
        return requires == null || FactorGate.passesGates(new GateSpec[] {requires}, lookup);
    }

    /**
     * How many of a worker's finds a log section lists: its {@code Show} formula read for the worker, rounded, held
     * between 0 and {@code keep}; {@code keep} itself when the section writes none. PURE.
     */
    public static int shown(@Nullable StationPage.Log log, @Nonnull FactorLookup lookup, int keep) {
        FactorFormula show = log == null ? null : log.getShow();
        if (show == null) {
            return Math.max(0, keep);
        }
        double value = show.evaluate(lookup.asFunction());
        if (!Double.isFinite(value)) {
            return 0;
        }
        return (int) Math.max(0L, Math.min(Math.max(0, keep), Math.round(value)));
    }

    /**
     * The lines of every section in {@code sections} (already {@link #visible}).
     *
     * @param tables   the tables the next cycle rolls under a trigger, or null when no piece stands on the station
     * @param lookup   the moment's snapshot of the worker as they would stand working here (with the piece, when there is one)
     * @param plain    the same snapshot with no work assumed, read for a pass that runs as the session ends (Completion)
     * @param finds    the worker's saved logs, or null when they have none attached
     * @param keep     the most finds a log may show ({@code Page.LogKeep})
     */
    @Nonnull
    public static List<SectionView> read(@Nonnull List<StationPage.Section> sections,
            @Nullable Function<String, LootEngine.Resolved> tables,
            @Nonnull FactorLookup lookup, @Nonnull FactorLookup plain, @Nullable StationFindsComponent finds, int keep) {
        List<SectionView> out = new ArrayList<>();
        for (StationPage.Section section : sections) {
            List<Message> lines = new ArrayList<>();
            StationPage.Odds odds = section.getOdds();
            if (odds != null) {
                lines.addAll(oddsLines(odds, tables, lookup, plain));
            }
            StationPage.Log log = section.getLog();
            if (log != null) {
                lines.addAll(logLines(section, log, lookup, finds, keep));
            }
            String titleKey = section.getTitleKey();
            out.add(new SectionView(titleKey == null || titleKey.isBlank() ? null : RpgMsg.tr(titleKey), lines));
        }
        return out;
    }

    @Nonnull
    private static List<Message> oddsLines(@Nonnull StationPage.Odds odds,
            @Nullable Function<String, LootEngine.Resolved> tables,
            @Nonnull FactorLookup atWork, @Nonnull FactorLookup plain) {
        if (tables == null) {
            return List.of(RpgMsg.tr("page.no_piece"));
        }
        String trigger = odds.effectiveTrigger();
        LootEngine.Resolved resolved = tables.apply(trigger);
        FactorLookup lookup = StationLootEngine.TRIGGER_COMPLETION.equalsIgnoreCase(trigger) ? plain : atWork;
        boolean drawsPools = StationLootEngine.TRIGGER_CYCLE.equalsIgnoreCase(trigger);
        List<LootOutlook.Odds> all = LootOutlook.odds(resolved, trigger, drawsPools, lookup);
        List<LootOutlook.Odds> shown = new ArrayList<>();
        String[] wanted = odds.getItems();
        if (wanted == null || wanted.length == 0) {
            shown.addAll(all);
        } else {
            for (String item : wanted) {
                for (LootOutlook.Odds each : all) {
                    if (item != null && item.equalsIgnoreCase(each.itemId())) {
                        shown.add(each);
                    }
                }
            }
        }
        List<Message> lines = new ArrayList<>();
        for (LootOutlook.Odds each : shown) {
            lines.add(oddsLine(each));
        }
        if (!lines.isEmpty()) {
            lines.add(RpgMsg.tr("page.odds_note"));
        }
        StationPage.NextFloor next = odds.getNextFloor();
        if (next != null && next.getFactor() != null && next.getLabelKey() != null
                && passes(next.getRequires(), lookup)) {
            Predicate<String> accepted = wanted == null || wanted.length == 0 ? null : id -> {
                for (String item : wanted) {
                    if (id != null && id.equalsIgnoreCase(item)) {
                        return true;
                    }
                }
                return false;
            };
            Double need = LootOutlook.nextFloor(resolved, trigger, next.getFactor(), next.getParam(), lookup, accepted);
            if (need != null) {
                Double own = lookup.resolve(next.getFactor(), next.getParam());
                lines.add(RpgMsg.tr(next.getLabelKey(), wholeUp(need), wholeDown(own == null ? 0.0 : own)));
            }
        }
        if (lines.isEmpty()) {
            lines.add(RpgMsg.tr("page.nothing"));
        }
        return lines;
    }

    /** One item's line: what is sure, the range, or the most with the chance of any. */
    @Nonnull
    static Message oddsLine(@Nonnull LootOutlook.Odds odds) {
        Message name = NativeNames.itemNameMsg(odds.itemId());
        int least = odds.band().least();
        int most = odds.band().most();
        if (least > 0 && least == most) {
            return RpgMsg.tr("page.odds_sure", name, least);
        }
        if (least > 0) {
            return RpgMsg.tr("page.odds_range", name, least, most);
        }
        return odds.chancePercent() < MIN_SHOWN_PERCENT
                ? RpgMsg.tr("page.odds_rare", name, most)
                : RpgMsg.tr("page.odds_chance", name, most, tenth(odds.chancePercent()));
    }

    @Nonnull
    private static List<Message> logLines(@Nonnull StationPage.Section section, @Nonnull StationPage.Log log,
            @Nonnull FactorLookup lookup, @Nullable StationFindsComponent finds, int keep) {
        List<Find> recent = finds == null ? List.of()
                : FindLogs.newest(finds.log(section.key()), shown(log, lookup, keep));
        if (recent.isEmpty()) {
            return List.of(RpgMsg.tr("page.log_empty"));
        }
        List<Message> lines = new ArrayList<>();
        for (Find find : recent) {
            Message name = NativeNames.itemNameMsg(find.item() == null ? "" : find.item());
            lines.add(!find.hasOdds() ? RpgMsg.tr("page.log_row_plain", name, find.count())
                    : find.chance() < MIN_SHOWN_PERCENT ? RpgMsg.tr("page.log_row_rare", name, find.count())
                    : RpgMsg.tr("page.log_row", name, find.count(), tenth(find.chance())));
        }
        return lines;
    }

    /** A percent shown to one decimal, a whole number staying whole. */
    static double tenth(double percent) {
        return Math.round(percent * 10.0) / 10.0;
    }

    private static long wholeUp(double value) {
        return (long) Math.ceil(value - 1e-9);
    }

    private static long wholeDown(double value) {
        return (long) Math.floor(value + 1e-9);
    }
}
