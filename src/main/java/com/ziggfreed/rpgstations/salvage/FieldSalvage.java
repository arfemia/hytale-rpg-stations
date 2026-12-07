package com.ziggfreed.rpgstations.salvage;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.joml.Vector3d;

import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.spatial.SpatialResource;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.entity.ItemUtils;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.entity.component.PropComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.modules.entity.item.PickupItemComponent;
import com.hypixel.hytale.server.core.modules.entity.item.PreventPickup;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatsModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.common.inventory.InventoryGrant;
import com.ziggfreed.common.loot.FactorLookup;
import com.ziggfreed.common.loot.LootEngine;
import com.ziggfreed.common.loot.LootRef;
import com.ziggfreed.common.recipe.ItemIdentity;
import com.ziggfreed.common.recipe.NativeRecipe;
import com.ziggfreed.common.recipe.RecipeIndex;
import com.ziggfreed.common.recipe.RecipeMaterial;
import com.ziggfreed.common.stats.StatIndexCache;
import com.ziggfreed.common.world.pull.LooseItemOwners;
import com.ziggfreed.rpgstations.api.FactorContext;
import com.ziggfreed.rpgstations.api.impl.FactorRegistryImpl;
import com.ziggfreed.rpgstations.loot.OutputItemResolver;
import com.ziggfreed.rpgstations.loot.StationLootEngine;
import com.ziggfreed.rpgstations.station.StationService;
import com.ziggfreed.rpgstations.util.Log;

/**
 * Field salvage: a piece of gear broken down where the player stands into what the game's own Salvage bench would
 * give for it, with no table. Nothing here restates a recipe: the return is the engine's own salvage recipe for the
 * piece ({@link RecipeIndex}, the recipes made at the bench named by the page), and what is not gear, or what the
 * Disenchanting Table's protect list refuses, is never offered.
 *
 * <p>Where a piece can come from: the player's hotbar and storage, and, for a player with {@link #REACH_STAT}, loose
 * items lying within that many blocks, never one another player threw, dropped or spilled at their death
 * ({@link #reachable}, asked when the page lists and again when it salvages). Every salvage takes ONE piece and runs
 * on the world thread in one step, so nothing else can touch the stack between the check and the take: the piece is
 * re-read from its slot (or its ground entity) and must still be the item the player picked, then it is taken first
 * (a failed take ends the salvage with nothing given), then the return is handed over hotbar-first, then storage,
 * then the ground at the player's feet, so a full bag never loses a piece of the return. The bonus tables are rolled
 * last and a failure there loses only the bonus, never the piece or the return. A closed page, a logout or a stack
 * moved or split between the pick and the press ends in a refusal that took nothing.
 */
public final class FieldSalvage {

    /** The stat that is how far, in blocks, a player's salvage reaches to loose items. Base 0: only the bag. */
    public static final String REACH_STAT = "FieldSalvageReach";

    /** The farthest a reach is read, in blocks, whatever the stat says. */
    public static final double REACH_CAP = 24.0;

    /** The most pieces the page lists, the bag's first and then the nearest on the ground. */
    public static final int MAX_LISTED = 40;

    /** The station id and action id the bonus tables are asked as, which a table's conditions may name. */
    static final String SOURCE = "Field_Salvage";

    private FieldSalvage() {
    }

    /** One piece the page offers: a bag slot, or a loose item. */
    public record Piece(boolean ground, int slot, @Nullable Ref<EntityStore> entity, @Nonnull ItemStack stack) {

        /** The value a dropdown row carries for this piece: where it is, and what it was when listed. */
        @Nonnull
        public String key() {
            return (ground ? "G:" + (entity == null ? -1 : entity.getIndex()) : "B:" + slot) + ":" + stack.getItemId();
        }
    }

    /** What a salvage came to. */
    public enum Outcome {
        /** The piece was broken down and its return handed over. */
        DONE,
        /** The choice is no longer a piece the player has, or no longer one that can be salvaged. */
        GONE,
        /** The piece has no salvage return. */
        NOTHING
    }

    /** The result of {@link #salvage}: the outcome and the name of the piece the line is about. */
    public record Result(@Nonnull Outcome outcome, @Nullable ItemStack piece) {
    }

    // ==================== what may be salvaged ====================

    /**
     * Whether {@code stack} is gear the page offers: it carries a gear type, no protect list refuses it, and the
     * engine has a salvage recipe for it at {@code bench}. {@code protectStation} and {@code protectAction} name the
     * protect lists' scope (the Disenchanting Table's by default).
     */
    public static boolean salvageable(@Nullable ItemStack stack, @Nonnull String bench, @Nonnull String protectStation,
            @Nonnull String protectAction) {
        if (ItemStack.isEmpty(stack) || StationService.refusedAsGear(protectStation, protectAction, stack)) {
            return false;
        }
        return !returnOf(stack, bench).isEmpty();
    }

    /**
     * What the engine's own salvage recipe gives for {@code stack}: its outputs at their native quantities, as
     * single-item lines (an output that is not a plain item is left out). Empty when the engine has no salvage recipe
     * made at {@code bench} that takes the piece. When several take it, the first by recipe id answers, as the bench's
     * own pick of a recipe is by that order.
     */
    @Nonnull
    public static List<ItemStack> returnOf(@Nullable ItemStack stack, @Nonnull String bench) {
        if (ItemStack.isEmpty(stack)) {
            return List.of();
        }
        NativeRecipe recipe = recipeFor(stack.getItemId(), bench);
        if (recipe == null) {
            return List.of();
        }
        List<ItemStack> out = new ArrayList<>();
        for (RecipeMaterial line : recipe.outputs()) {
            if (line.itemId() != null && line.quantity() > 0) {
                out.add(new ItemStack(line.itemId(), line.quantity()));
            }
        }
        return out;
    }

    @Nullable
    private static NativeRecipe recipeFor(@Nonnull String itemId, @Nonnull String bench) {
        for (NativeRecipe recipe : RecipeIndex.live().catalog().consuming(ItemIdentity.ofId(itemId))) {
            if (recipe.madeAt(bench) && !recipe.outputs().isEmpty()) {
                return recipe;
            }
        }
        return null;
    }

    // ==================== what the player has ====================

    /** The pieces the player's salvage offers now: the bag's first, then loose items within reach, nearest first. */
    @Nonnull
    public static List<Piece> candidates(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            @Nonnull String bench, @Nonnull String protectStation, @Nonnull String protectAction) {
        List<Piece> pieces = new ArrayList<>();
        ItemContainer bag = InventoryComponent.getCombined(store, ref, InventoryComponent.HOTBAR_FIRST);
        for (short slot = 0; slot < bag.getCapacity() && pieces.size() < MAX_LISTED; slot++) {
            ItemStack stack = bag.getItemStack(slot);
            if (salvageable(stack, bench, protectStation, protectAction)) {
                pieces.add(new Piece(false, slot, null, stack));
            }
        }
        PlayerRef taker = store.getComponent(ref, PlayerRef.getComponentType());
        double reach = taker == null ? 0.0 : reachOf(store, ref);
        if (reach > 0.0) {
            for (Ref<EntityStore> loose : looseWithin(store, ref, reach, taker.getUuid())) {
                if (pieces.size() >= MAX_LISTED) {
                    break;
                }
                ItemStack stack = looseStack(store, loose);
                if (stack != null && stack.getQuantity() == 1
                        && salvageable(stack, bench, protectStation, protectAction)) {
                    pieces.add(new Piece(true, -1, loose, stack));
                }
            }
        }
        return pieces;
    }

    /** How far, in blocks, the player's salvage reaches to loose items: the stat, held between 0 and the cap. */
    public static double reachOf(@Nonnull ComponentAccessor<EntityStore> accessor, @Nonnull Ref<EntityStore> ref) {
        int index = StatIndexCache.resolveCurrent(REACH_STAT);
        if (index == StatIndexCache.UNRESOLVED) {
            return 0.0;
        }
        EntityStatMap stats = accessor.getComponent(ref, EntityStatsModule.get().getEntityStatMapComponentType());
        EntityStatValue value = stats != null ? stats.get(index) : null;
        double reach = value == null ? 0.0 : value.getMax();
        return Double.isFinite(reach) ? Math.max(0.0, Math.min(REACH_CAP, reach)) : 0.0;
    }

    /**
     * The loose items within {@code reach} of the player, nearest first, that {@code taker} may take from afar
     * ({@link #reachable}); {@link #looseStack} then asks whether the game's own pickup would take each.
     */
    @Nonnull
    private static List<Ref<EntityStore>> looseWithin(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            double reach, @Nonnull UUID taker) {
        TransformComponent own = store.getComponent(ref, TransformComponent.getComponentType());
        SpatialResource<Ref<EntityStore>, EntityStore> items = store.getResource(
                EntityModule.get().getItemSpatialResourceType());
        if (own == null || items == null) {
            return List.of();
        }
        List<Ref<EntityStore>> found = new ArrayList<>(SpatialResource.getThreadLocalReferenceList());
        found.clear();
        items.getSpatialStructure().ordered(new Vector3d(own.getPosition()), reach, found);
        return reachable(found, taker);
    }

    /**
     * The loose items of {@code found}, in order, that {@code taker} may take from afar: CommonLib's one rule for a
     * remote reach ({@link LooseItemOwners#mayTake}), so an item another player threw, dropped or spilled at their
     * death is left out, and an unmarked item or the taker's own is kept. Both the listing ({@link #candidates}) and
     * the salvage itself ({@link #salvage}, at the moment it takes the piece) read loose items only through here, so a
     * page left open never takes an item that is not the player's to take.
     */
    @Nonnull
    static List<Ref<EntityStore>> reachable(@Nonnull List<Ref<EntityStore>> found, @Nonnull UUID taker) {
        List<Ref<EntityStore>> kept = new ArrayList<>(found.size());
        for (Ref<EntityStore> item : found) {
            if (LooseItemOwners.mayTake(item, taker)) {
                kept.add(item);
            }
        }
        return kept;
    }

    /** The stack a loose item holds when the game's own pickup would take it, else null. */
    @Nullable
    private static ItemStack looseStack(@Nonnull ComponentAccessor<EntityStore> accessor, @Nullable Ref<EntityStore> item) {
        if (item == null || !item.isValid()) {
            return null;
        }
        ItemComponent loose = accessor.getComponent(item, ItemComponent.getComponentType());
        if (loose == null || !loose.canPickUp() || accessor.getComponent(item, PreventPickup.getComponentType()) != null
                || accessor.getComponent(item, PickupItemComponent.getComponentType()) != null
                || accessor.getComponent(item, Interactable.getComponentType()) != null
                || accessor.getComponent(item, PropComponent.getComponentType()) != null) {
            return null;
        }
        ItemStack stack = loose.getItemStack();
        return ItemStack.isEmpty(stack) ? null : stack;
    }

    // ==================== the salvage ====================

    /**
     * Break down the piece {@code key} names ({@link Piece#key}). The piece is re-read and must still be that item
     * and still salvageable; it is taken, its return handed over, and {@code bonus} rolled. See the class note for
     * every path an item takes.
     */
    @Nonnull
    public static Result salvage(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            @Nonnull Player player, @Nonnull PlayerRef playerRef, @Nonnull String key, @Nonnull String bench,
            @Nonnull String protectStation, @Nonnull String protectAction, @Nullable LootRef bonus) {
        String[] parts = key.split(":", 3);
        if (parts.length != 3 || parts[2].isEmpty()) {
            return new Result(Outcome.GONE, null);
        }
        boolean ground = "G".equals(parts[0]);
        int where;
        try {
            where = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return new Result(Outcome.GONE, null);
        }
        ItemStack piece;
        Ref<EntityStore> entity = null;
        ItemContainer bag = null;
        short slot = -1;
        if (ground) {
            double reach = reachOf(store, ref);
            for (Ref<EntityStore> loose : reach > 0.0 ? looseWithin(store, ref, reach, playerRef.getUuid())
                    : List.<Ref<EntityStore>>of()) {
                if (loose.getIndex() == where) {
                    entity = loose;
                }
            }
            piece = entity == null ? null : looseStack(store, entity);
            if (piece != null && piece.getQuantity() != 1) {
                piece = null;
            }
        } else {
            bag = InventoryComponent.getCombined(store, ref, InventoryComponent.HOTBAR_FIRST);
            if (where < 0 || where >= bag.getCapacity()) {
                return new Result(Outcome.GONE, null);
            }
            slot = (short) where;
            piece = bag.getItemStack(slot);
        }
        if (ItemStack.isEmpty(piece) || !piece.getItemId().equalsIgnoreCase(parts[2])
                || !salvageable(piece, bench, protectStation, protectAction)) {
            return new Result(Outcome.GONE, null);
        }
        List<ItemStack> gives = returnOf(piece, bench);
        if (gives.isEmpty()) {
            return new Result(Outcome.NOTHING, piece);
        }
        // The take comes first and is the only step that can refuse: a stack that moved or split since the pick
        // fails the matched removal and nothing is given.
        if (ground) {
            if (!entity.isValid()) {
                return new Result(Outcome.GONE, null);
            }
            store.removeEntity(entity, RemoveReason.REMOVE);
        } else if (!bag.removeItemStackFromSlot(slot, piece, 1).succeeded()) {
            return new Result(Outcome.GONE, null);
        }
        for (ItemStack give : gives) {
            hand(store, ref, player, give);
        }
        try {
            rollBonus(store, ref, player, playerRef, piece, gives, bonus);
        } catch (Throwable t) {
            Log.warn("FIELD SALVAGE bonus could not be rolled, so only the plain return was given: " + t.getMessage());
        }
        return new Result(Outcome.DONE, piece);
    }

    /** One stack to the player: hotbar, then storage, then the ground at their feet. Never throws. */
    private static void hand(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref, @Nonnull Player player,
            @Nonnull ItemStack give) {
        try {
            InventoryGrant.grant(player, give, rest -> ItemUtils.dropItem(ref, rest, store));
        } catch (Throwable t) {
            Log.warn("FIELD SALVAGE could not hand over " + give.getItemId() + ": " + t.getMessage());
        }
    }

    /**
     * Roll the page's bonus tables against the piece, as the Disenchanting Table's tables are rolled against the piece
     * on it: the piece is the factor context's item, so its level, quality and wear are what a table's gates read. An
     * extra unit of the return's main material (the {@code rpgstations:output_items} kind) is summed over the pass and
     * resolved to whole items once.
     */
    private static void rollBonus(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
            @Nonnull Player player, @Nonnull PlayerRef playerRef, @Nonnull ItemStack piece,
            @Nonnull List<ItemStack> gives, @Nullable LootRef bonus) {
        if (bonus == null || bonus.isEmpty()) {
            return;
        }
        LootEngine.Resolved resolved = StationLootEngine.resolve(bonus, SOURCE);
        if (resolved.rolls().isEmpty() && resolved.pools().isEmpty()) {
            return;
        }
        UUID uuid = playerRef.getUuid();
        FactorContext context = FactorContext.builder().store(store).playerRef(playerRef).playerId(uuid)
                .stationId(SOURCE).actionId(SOURCE).sessionSeconds(0L).cycleIndex(0).item(piece).build();
        FactorLookup lookup = FactorRegistryImpl.getInstance().snapshotFor(context);
        TransformComponent at = store.getComponent(ref, TransformComponent.getComponentType());
        int x = at == null ? 0 : (int) Math.floor(at.getPosition().x);
        int y = at == null ? 0 : (int) Math.floor(at.getPosition().y);
        int z = at == null ? 0 : (int) Math.floor(at.getPosition().z);
        StationLootEngine.GrantResult result = StationLootEngine.rollAndGrant(resolved,
                StationLootEngine.TRIGGER_CYCLE, lookup, player, playerRef, SOURCE, SOURCE, 0, null, store, x, y, z);
        int extra = OutputItemResolver.resolve(result.getOutputItems(), () -> ThreadLocalRandom.current().nextDouble());
        if (extra > 0 && !gives.isEmpty()) {
            hand(store, ref, player, new ItemStack(gives.get(0).getItemId(), extra));
        }
    }

    /** The item's own translation key for a dropdown label, or null when the item is unknown. */
    @Nullable
    public static String nameKeyOf(@Nonnull String itemId) {
        try {
            Item item = Item.getAssetMap().getAsset(itemId);
            return item == null ? null : item.getTranslationKey();
        } catch (Throwable t) {
            return null;
        }
    }

    /** A bench or scope word in the case the engine's ids use: trimmed, never null. */
    @Nonnull
    public static String word(@Nullable String value, @Nonnull String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    /** True when {@code a} and {@code b} name the same id, whatever their case. */
    static boolean same(@Nullable String a, @Nullable String b) {
        return a != null && b != null && a.toLowerCase(Locale.ROOT).equals(b.toLowerCase(Locale.ROOT));
    }
}
