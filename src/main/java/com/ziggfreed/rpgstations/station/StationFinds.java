package com.ziggfreed.rpgstations.station;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.common.loot.FactorLookup;
import com.ziggfreed.common.loot.LootEngine;
import com.ziggfreed.common.loot.Roll;
import com.ziggfreed.common.loot.reward.LootOutlook;
import com.ziggfreed.common.playerdata.PlayerRecords;
import com.ziggfreed.rpgstations.asset.StationAsset;
import com.ziggfreed.rpgstations.loot.StationLootEngine;
import com.ziggfreed.rpgstations.asset.StationPage;
import com.ziggfreed.rpgstations.station.StationFindsComponent.Find;
import com.ziggfreed.rpgstations.util.Log;

/**
 * The finds log's two halves, where a station find is paid. {@link #planFor} runs just BEFORE a pass rolls: it asks
 * which log sections of the action's station page this worker holds and, when any, reads the odds of every item the
 * tables could pay ({@link LootOutlook#odds}, the same reading the page shows), against the very snapshot the pass
 * rolls with. {@link #record} runs once the pass has paid: each find (an item a roll not authored {@code Expected}
 * paid, the same notion the HUD's lucky row uses) is appended to the worker's log, bounded by {@code Page.LogKeep}.
 * A worker who holds no log section costs the pass one cached extension lookup and one gate check per section, and nothing else.
 */
public final class StationFinds {

    /** What a pass remembers of the moment before it rolled: the log sections to write and the odds of each item. */
    public record Plan(@Nonnull List<String> sectionKeys, @Nonnull Map<String, Double> chances) {
    }

    private StationFinds() {
    }

    /**
     * The plan for a pass at {@code stationId}'s action {@code actionId}, or null when this worker keeps no log there.
     *
     * @param trigger the trigger the pass asks (a Cycle pass also draws the tables' pools)
     */
    @Nullable
    public static Plan planFor(@Nonnull String stationId, @Nonnull String actionId, @Nonnull LootEngine.Resolved resolved,
            @Nonnull String trigger, boolean drawsPools, @Nonnull FactorLookup lookup) {
        try {
            StationAsset asset = StationCatalog.getInstance().getStation(stationId);
            String target = asset == null ? null : ActionResolver.actionTargetId(asset, actionId);
            if (target == null) {
                return null;
            }
            List<String> keys = new ArrayList<>();
            for (StationPage.Section section : StationPages.visible(
                    ExtensionCatalog.getInstance().pageSectionsFor(stationId, target), lookup)) {
                if (section.getLog() != null) {
                    keys.add(section.key());
                }
            }
            if (keys.isEmpty()) {
                return null;
            }
            // A find is paid by a roll not authored Expected, so its odds are read over those rolls (and the pools)
            // alone: a wage of the same item in the pass never lends its chance to a find.
            List<Roll> findRolls = new ArrayList<>();
            for (Roll roll : resolved.rolls()) {
                if (roll != null && !roll.isExpected()) {
                    findRolls.add(roll);
                }
            }
            Map<String, Double> chances = new HashMap<>();
            for (LootOutlook.Odds odds : LootOutlook.odds(new LootEngine.Resolved(findRolls, resolved.pools()), trigger,
                    drawsPools, lookup)) {
                chances.put(odds.itemId().toLowerCase(Locale.ROOT), odds.chancePercent());
            }
            return new Plan(List.copyOf(keys), chances);
        } catch (Throwable t) {
            Log.fine("STATION finds log could not plan a pass: " + t.getMessage());
            return null;
        }
    }

    /**
     * Write the finds a paid pass reported ({@code GrantResult.getFoundItems}) to every log section its plan names, on
     * the worker's own record. Never throws: a worker with no component (it did not attach) loses the line, not the
     * pass.
     */
    public static void record(@Nonnull Store<EntityStore> store, @Nullable Ref<EntityStore> ref,
            @Nonnull StationLootEngine.GrantResult result) {
        Plan plan = result.getFindPlan();
        Map<String, Integer> found = result.getFoundItems();
        if (plan == null || ref == null || !ref.isValid() || found.isEmpty()) {
            return;
        }
        try {
            ComponentType<EntityStore, StationFindsComponent> type = StationFindsComponent.getComponentType();
            StationFindsComponent component = type == null ? null : store.getComponent(ref, type);
            if (component == null) {
                return;
            }
            long now = System.currentTimeMillis();
            List<Find> finds = new ArrayList<>();
            for (Map.Entry<String, Integer> entry : found.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null || entry.getValue() <= 0) {
                    continue;
                }
                Double chance = plan.chances().get(entry.getKey().toLowerCase(Locale.ROOT));
                finds.add(new Find(entry.getKey(), entry.getValue(), chance == null ? Find.NO_ODDS : chance, now));
            }
            int keep = SettingsCatalog.getInstance().current().effectiveLogKeep();
            for (String key : plan.sectionKeys()) {
                component.append(key, finds, keep);
            }
            PlayerRecords.changed(store, ref, StationFindsComponent.REGISTRY_ID);
        } catch (Throwable t) {
            Log.fine("STATION finds log write failed: " + t.getMessage());
        }
    }
}
