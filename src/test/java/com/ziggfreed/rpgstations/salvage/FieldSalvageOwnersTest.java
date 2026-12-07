package com.ziggfreed.rpgstations.salvage;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.common.world.pull.LooseItemMarks;

/**
 * Field Salvage's reach to loose items asks CommonLib's one rule ({@code LooseItemOwners.mayTake}): an item another
 * player threw, dropped or spilled at their death is never listed or salvaged, while an unmarked item and the
 * salvager's own are. The listing and the salvage both read loose items only through {@link FieldSalvage#reachable},
 * so holding that seam to the rule holds both paths.
 */
class FieldSalvageOwnersTest {

    private static final UUID SALVAGER = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    private static final String SWORD = "Weapon_Sword_Iron";

    @AfterEach
    void forgetMarks() {
        LooseItemMarks.clear();
    }

    private static Ref<EntityStore> item(int index) {
        return new Ref<>((Store<EntityStore>) null, index);
    }

    @Test
    void anotherPlayersItemIsLeftOutWhileUnmarkedAndOwnItemsStayInOrder() {
        Ref<EntityStore> unmarked = item(1);
        Ref<EntityStore> theirs = item(2);
        Ref<EntityStore> own = item(3);
        LooseItemMarks.markAs(theirs, OTHER, SWORD);
        LooseItemMarks.markAs(own, SALVAGER, SWORD);

        assertEquals(List.of(unmarked, own), FieldSalvage.reachable(List.of(unmarked, theirs, own), SALVAGER));
    }

    @Test
    void theItemsOwnerStillReachesIt() {
        Ref<EntityStore> theirs = item(4);
        LooseItemMarks.markAs(theirs, OTHER, SWORD);

        assertEquals(List.of(theirs), FieldSalvage.reachable(List.of(theirs), OTHER));
        assertEquals(List.of(), FieldSalvage.reachable(List.of(theirs), SALVAGER));
    }
}
