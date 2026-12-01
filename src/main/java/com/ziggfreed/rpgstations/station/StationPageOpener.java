package com.ziggfreed.rpgstations.station;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.common.loot.FactorLookup;
import com.ziggfreed.common.loot.LootEngine;
import com.ziggfreed.common.loot.LootRef;
import com.ziggfreed.common.progress.gate.GateQuery;
import com.ziggfreed.rpgstations.api.FactorContext;
import com.ziggfreed.rpgstations.api.impl.FactorRegistryImpl;
import com.ziggfreed.rpgstations.asset.StationAsset;
import com.ziggfreed.rpgstations.asset.StationPage;
import com.ziggfreed.rpgstations.i18n.RpgMsg;
import com.ziggfreed.rpgstations.loot.StationLootEngine;
import com.ziggfreed.rpgstations.pages.RpgStationPage;
import com.ziggfreed.rpgstations.util.Log;

/**
 * How a worker reaches a station's page, and how they are told it is there. A crouched press at a station with an
 * EMPTY hand opens it, for a worker who holds at least one section of it ({@link ExtensionCatalog#pageSectionsFor});
 * a worker who holds none, or who carries something, gets the press as before (placing a piece, starting work). The
 * first time such a worker loads a piece at a station this run, one line tells them the page is there (taught at the
 * point of use, never left to a store page). The odds a section reads are for the piece the next pass works
 * (the queue's next filled socket under {@code Work.Queue}, else the first Item socket); with none standing it says so.
 */
final class StationPageOpener {

    /** Workers already told about the page this login (the line shows once per worker per login, never more). */
    private static final Set<UUID> HINTED = ConcurrentHashMap.newKeySet();

    private static final String HYTALE_STAT = "hytale:stat";
    private static final String STATION_STAT = "ziggfreedcommon:station_stat_now";

    private StationPageOpener() {
    }

    /**
     * Open the page when this press asks for it. {@code true} only when the page opened (the caller then ends the
     * press); {@code false} leaves the press to the station as always. Never throws.
     */
    static boolean open(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref, @Nonnull Player player,
            @Nonnull PlayerRef playerRef, @Nonnull StationAsset asset, @Nullable StationCustodyClaim claim,
            int blockX, int blockY, int blockZ) {
        try {
            if (!handIsEmpty(store, ref)) {
                return false;
            }
            UUID playerUuid = playerRef.getUuid();
            StationCustodyClaim mine = claim != null && !claim.isEmpty() && claim.ownerId.equals(playerUuid) ? claim : null;
            ActionResolver.ResolvedAction action = actionToRead(asset, mine);
            if (action == null || playerUuid == null) {
                return false;
            }
            String target = ActionResolver.actionTargetId(asset, action.getActionId());
            List<StationPage.Section> sections = target == null ? List.of()
                    : ExtensionCatalog.getInstance().pageSectionsFor(asset.getId(), target);
            ItemStack piece = mine == null ? null : StationService.nextPiece(mine, action);
            FactorLookup plain = lookupFor(store, playerRef, playerUuid, asset, target, action, player, piece);
            FactorLookup lookup = atStation(plain, asset.getId());
            List<StationPage.Section> visible = StationPages.visible(sections, lookup);
            if (visible.isEmpty()) {
                return false;
            }
            Function<String, LootEngine.Resolved> tables = piece == null ? null : trigger -> tablesFor(asset, action,
                    trigger, lookup);
            ComponentType<EntityStore, StationFindsComponent> type = StationFindsComponent.getComponentType();
            StationFindsComponent finds = type == null ? null : store.getComponent(ref, type);
            int keep = SettingsCatalog.getInstance().current().effectiveLogKeep();
            return RpgStationPage.open(ref, store, StationPages.read(visible, tables, lookup, plain, finds, keep));
        } catch (Throwable t) {
            Log.warn("STATION page could not open: " + t.getMessage(), t);
            return false;
        }
    }

    /**
     * Tell a worker who holds a section of this action's page, once per login, that it is there. Called as they load
     * the station. Never throws.
     */
    static void hintOnce(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef playerRef,
            @Nonnull Player player, @Nonnull StationAsset asset, @Nonnull ActionResolver.ResolvedAction action,
            @Nullable StationCustodyClaim claim) {
        UUID playerUuid = playerRef.getUuid();
        if (playerUuid == null || HINTED.contains(playerUuid)) {
            return;
        }
        try {
            String target = ActionResolver.actionTargetId(asset, action.getActionId());
            List<StationPage.Section> sections = target == null ? List.of()
                    : ExtensionCatalog.getInstance().pageSectionsFor(asset.getId(), target);
            if (sections.isEmpty()) {
                return;
            }
            FactorLookup lookup = lookupFor(store, playerRef, playerUuid, asset, target, action, player, null);
            if (!StationPages.visible(sections, lookup).isEmpty() && HINTED.add(playerUuid)) {
                StationService.toast(playerRef, RpgMsg.tr("page.hint_toast"));
            }
        } catch (Throwable t) {
            Log.fine("STATION page hint failed: " + t.getMessage());
        }
    }

    /** Forget a worker who left, so the set holds only who is here. */
    static void forget(@Nonnull UUID playerUuid) {
        HINTED.remove(playerUuid);
    }

    private static boolean handIsEmpty(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref) {
        InventoryComponent.Hotbar hotbar = store.getComponent(ref, InventoryComponent.Hotbar.getComponentType());
        return hotbar == null || ItemStack.isEmpty(hotbar.getActiveItem());
    }

    /**
     * The tables the next cycle rolls for this worker under {@code trigger}: a Cycle read joins the passes the
     * action's program rolls ({@link StationRollPlan}), a Completion read is the action's Bonus alone (the one pass
     * at the end of a session).
     */
    @Nonnull
    private static LootEngine.Resolved tablesFor(@Nonnull StationAsset asset, @Nonnull ActionResolver.ResolvedAction action,
            @Nonnull String trigger, @Nonnull FactorLookup lookup) {
        LootRef bonus = StationService.effectiveBonus(asset, action);
        if (StationLootEngine.TRIGGER_COMPLETION.equalsIgnoreCase(trigger)) {
            return StationLootEngine.resolve(bonus);
        }
        return StationRollPlan.resolveAll(StationRollPlan.cyclePasses(
                StationService.effectiveProgramSteps(asset, action), bonus, lookup));
    }

    /**
     * The action whose page to read: the one standing in the worker's own claim, else the first of the station's
     * actions that carries any page section.
     */
    @Nullable
    private static ActionResolver.ResolvedAction actionToRead(@Nonnull StationAsset asset,
            @Nullable StationCustodyClaim mine) {
        if (mine != null && mine.actionId != null) {
            return ActionResolver.resolve(asset, mine.actionId);
        }
        List<String> ids = new ArrayList<>(ActionResolver.actionIds(asset));
        for (String actionId : ids) {
            String target = ActionResolver.actionTargetId(asset, actionId);
            if (target != null && !ExtensionCatalog.getInstance().pageSectionsFor(asset.getId(), target).isEmpty()) {
                return ActionResolver.resolve(asset, actionId);
            }
        }
        return null;
    }

    @Nonnull
    private static FactorLookup lookupFor(@Nonnull Store<EntityStore> store, @Nonnull PlayerRef playerRef,
            @Nonnull UUID playerUuid, @Nonnull StationAsset asset, @Nullable String target,
            @Nonnull ActionResolver.ResolvedAction action, @Nonnull Player player, @Nullable ItemStack piece) {
        FactorContext context = StationService.buildGatherFactorContext(store, playerRef, playerUuid, asset.getId(),
                target, action, player, 1, piece);
        return FactorRegistryImpl.getInstance().snapshotFor(context);
    }

    /**
     * {@code base} with every {@code hytale:stat} reading answered as it WOULD read while the worker works here
     * ({@code ziggfreedcommon:station_stat_now}, {@code <Stat>@<Station>}): the page is read away from the work, where a
     * share bound to working at the station is off, and the roll counts it when its session and piece knobs hold for
     * the first cycle and the piece on the table. A stat the reading cannot answer keeps its plain reading. Anything
     * the worker holds in hand while working is not counted (the page opens with an empty hand), which the page says.
     * A Completion read keeps the plain reading: that pass runs as the session ends, with the shares off. A gate
     * (a {@code Requires}) asks the base query, so a gate that reads a station stat sees the away reading.
     */
    @Nonnull
    static FactorLookup atStation(@Nonnull FactorLookup base, @Nonnull String stationId) {
        return new FactorLookup() {
            @Override
            public com.ziggfreed.common.factor.FactorContext context() { // FQN-OK: clashes with this mod's own FactorContext
                return base.context();
            }

            @Override
            public Double resolve(@Nonnull String factorId, @Nullable String param) {
                if (HYTALE_STAT.equalsIgnoreCase(factorId) && param != null && !param.isBlank()) {
                    Double atStation = base.resolve(STATION_STAT, param.trim() + "@" + stationId);
                    if (atStation != null) {
                        return atStation;
                    }
                }
                return base.resolve(factorId, param);
            }

            @Override
            public GateQuery gateQuery() {
                return base.gateQuery();
            }

            @Override
            public double chanceBonusPercent() {
                return base.chanceBonusPercent();
            }

            @Override
            public int pityMisses(@Nonnull String pityKey) {
                return base.pityMisses(pityKey);
            }
        };
    }
}
