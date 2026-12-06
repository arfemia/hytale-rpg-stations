package com.ziggfreed.rpgstations.util;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.joml.Vector3d;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.spatial.SpatialResource;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.inventory.transaction.ItemStackTransaction;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.common.world.BuildPermission;

/**
 * A station's overflow chests ({@code Work.Overflow}): while a worker's session pass runs with a reach above 0
 * ({@link #during}), whatever that pass would drop on the ground at the station ({@link ItemDropUtil#dropAtBlock},
 * the one ground sink) first goes into the chests within that many blocks of the station, nearest first, and only
 * what they cannot take reaches the ground. The chests are the engine's own item-container blocks, found through
 * its spatial index the way the crafting benches find the chests they draw from.
 *
 * <p><b>Whose chests.</b> Only a chest at a cell where the worker could change a block themselves (CommonLib's
 * {@code BuildPermission.allowsPlacement} with their game mode, the check the family's walls, gather shapes and bag
 * placements make): never in a world whose building is off (the Forgotten Temple, the hub) nor in a protected
 * environment. The engine itself asks nothing before a player opens a chest, so nothing finer exists to ask.
 *
 * <p><b>Where each item goes.</b> Every stack bound for the ground is offered to one chest after another through the
 * engine's own add ({@code ItemContainer.addItemStack}), whose transaction answers what it could not take: each item
 * is in that chest, or in the remainder offered to the next chest, never both, so nothing is copied; what no chest
 * takes is handed back to the ground drop unchanged, so nothing is eaten. A full chest takes nothing and passes it all
 * on; a chest broken or unloaded is no longer in the index (its ref no longer valid) and is passed over; the whole step
 * runs on the world thread inside one pass, so no logout, unload or second player's press lands between an offer and
 * its answer. Any failure hands every stack not yet placed back to the ground.
 */
public final class OverflowChests {

    /** The pass running on this thread: its reach and the worker's game mode (null when unknown). */
    private record Pass(int reach, @Nullable GameMode gameMode) {
    }

    /** The pass running on this thread; null outside one. */
    private static final ThreadLocal<Pass> PASS = new ThreadLocal<>();

    private OverflowChests() {
    }

    /**
     * Run {@code pass} with chests within {@code reach} blocks taking its overflow (0 or less: none), each only where
     * the worker ({@code gameMode}) could change a block themselves (CommonLib's {@code BuildPermission}).
     */
    public static boolean during(int reach, @Nullable GameMode gameMode, @Nonnull BooleanSupplier pass) {
        if (reach <= 0) {
            return pass.getAsBoolean();
        }
        Pass outer = PASS.get();
        PASS.set(new Pass(reach, gameMode));
        try {
            return pass.getAsBoolean();
        } finally {
            if (outer == null) {
                PASS.remove();
            } else {
                PASS.set(outer);
            }
        }
    }

    /**
     * What is left of {@code stacks} once the chests within the running pass's reach of {@code (x, y, z)} took what
     * they could; {@code stacks} itself outside a pass with a reach. Never throws.
     */
    @Nonnull
    static List<ItemStack> into(@Nonnull Store<EntityStore> store, int x, int y, int z,
            @Nonnull List<ItemStack> stacks) {
        Pass pass = PASS.get();
        if (pass == null || pass.reach() <= 0 || stacks.isEmpty()) {
            return stacks;
        }
        int reach = pass.reach();
        List<ItemStack> left = new ArrayList<>(stacks);
        try {
            World world = store.getExternalData().getWorld();
            Store<ChunkStore> chunks = world.getChunkStore().getStore();
            SpatialResource<Ref<ChunkStore>, ChunkStore> index =
                    chunks.getResource(BlockModule.get().getItemContainerSpatialResourceType());
            List<Ref<ChunkStore>> found = SpatialResource.getThreadLocalReferenceList();
            index.getSpatialStructure().ordered3DAxis(new Vector3d(x, y, z), reach, reach, reach, found);
            List<Ref<ChunkStore>> chests = new ArrayList<>(found);
            for (Ref<ChunkStore> ref : chests) {
                if (left.isEmpty()) {
                    break;
                }
                if (!ref.isValid() || !mayUse(world, chunks, ref, pass.gameMode())) {
                    continue;
                }
                ItemContainerBlock chest = chunks.getComponent(ref, ItemContainerBlock.getComponentType());
                ItemContainer container = chest != null ? chest.getItemContainer() : null;
                if (container == null) {
                    continue;
                }
                left = offer(container, left);
            }
            return left;
        } catch (Throwable t) {
            Log.warn("STATION overflow chests failed; the rest drops at the station: " + t);
            return left;
        }
    }

    /**
     * May the worker put things in the chest at {@code ref}? Only where they could change a block themselves: the
     * family's one check before a player changes a block (CommonLib's {@code BuildPermission.allowsPlacement}, the
     * engine's own two refusals: a world whose building is off, such as the Forgotten Temple and the hub, and a
     * protected environment), asked at the chest's cell. The engine asks nothing before a chest opens, so this is the
     * nearest honest rule. A chest whose cell cannot be read is passed over.
     */
    private static boolean mayUse(@Nonnull World world, @Nonnull Store<ChunkStore> chunks, @Nonnull Ref<ChunkStore> ref,
            @Nullable GameMode gameMode) {
        BlockModule.BlockStateInfo info = chunks.getComponent(ref, BlockModule.BlockStateInfo.getComponentType());
        if (info == null) {
            return false;
        }
        ChunkSection section = chunks.getComponent(info.getSectionRef(), ChunkSection.getComponentType());
        if (section == null) {
            return false;
        }
        int index = info.getIndex();
        int cx = ChunkUtil.worldCoordFromLocalCoord(section.getX(), ChunkUtil.xFromIndex(index));
        int cy = ChunkUtil.worldCoordFromLocalCoord(section.getY(), ChunkUtil.yFromIndex(index));
        int cz = ChunkUtil.worldCoordFromLocalCoord(section.getZ(), ChunkUtil.zFromIndex(index));
        return BuildPermission.allowsPlacement(world, gameMode, cx, cy, cz);
    }

    /**
     * Offer each of {@code stacks} to {@code container}: what it could not take, in order. Never throws: an add that
     * throws (an item the engine refuses outright) keeps that stack whole for the next chest or the ground, and every
     * stack offered before it keeps its own answer, so a failure part-way never hands back what a chest already took.
     */
    @Nonnull
    private static List<ItemStack> offer(@Nonnull ItemContainer container, @Nonnull List<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            ItemStack remainder;
            try {
                remainder = remainderOf(container.addItemStack(stack), stack);
            } catch (Throwable t) {
                remainder = stack;
            }
            if (remainder != null) {
                out.add(remainder);
            }
        }
        return out;
    }

    /**
     * What an add left of {@code offered}; null when all of it landed. The engine's remainder is the true leftover on
     * every add it ran (all of it when nothing fit, the rest after a partial add, empty when all fit); only its shared
     * failed transaction carries no remainder, and it added nothing, so all of {@code offered} is left.
     */
    @Nullable
    static ItemStack remainderOf(@Nullable ItemStackTransaction t, @Nonnull ItemStack offered) {
        if (t == null) {
            return offered;
        }
        ItemStack remainder = t.getRemainder();
        if (remainder == null) {
            return t.succeeded() ? null : offered;
        }
        return remainder.isEmpty() ? null : remainder;
    }
}
