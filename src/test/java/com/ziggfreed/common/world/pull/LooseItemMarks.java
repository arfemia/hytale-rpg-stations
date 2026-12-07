package com.ziggfreed.common.world.pull;

import java.util.UUID;

import javax.annotation.Nonnull;

import org.joml.Vector3d;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/**
 * Test access to CommonLib's loose-item owner marks for this mod's tests: marks an item as a player's the way the
 * library marks a player's own drop (a noted drop, then the item appearing beside the note), with no engine store and
 * no saved mark, so a remote reach here can be held to {@link LooseItemOwners#mayTake} itself rather than a copy of
 * it. It sits in the library's package because the mark's entry point is package-private there; it ships nowhere.
 */
public final class LooseItemMarks {

    /** Where every test drop is noted and appears: one spot, well inside the note's reach. */
    private static final Vector3d AT = new Vector3d(0.0, 64.0, 0.0);

    private LooseItemMarks() {
    }

    /** Mark {@code item} (an item of {@code itemId}) as {@code owner}'s, as a drop of theirs would be. */
    public static void markAs(@Nonnull Ref<EntityStore> item, @Nonnull UUID owner, @Nonnull String itemId) {
        LooseItemOwners.noteDrop(null, owner, AT, itemId);
        LooseItemOwners.appeared(item, null, null, itemId, AT);
    }

    /** Forget every mark and note. */
    public static void clear() {
        LooseItemOwners.clear();
    }
}
