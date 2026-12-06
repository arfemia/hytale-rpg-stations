package com.ziggfreed.rpgstations.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ziggfreed.common.loot.FactorLookup;
import com.ziggfreed.common.loot.LootRef;
import com.ziggfreed.rpgstations.asset.StationStep;

/**
 * The passes one cycle rolls, read the way the dispatch decides them: the station page shows the odds of exactly
 * these, so a program that rolls its Bonus at a beat, at its end or never must read the same here.
 */
class StationRollPlanTest {

    private static final LootRef BONUS = LootRef.of(new String[] {"Bonus_Table"}, null);
    private static final LootRef BEAT = LootRef.of(new String[] {"Beat_Table"}, null);

    @Test
    void anActionWithNoStepsRollsItsBonusOnce() {
        assertEquals(List.of(BONUS), StationRollPlan.cyclePasses(List.of(), BONUS, FactorLookup.none()));
    }

    @Test
    void anAuthoredProgramWithNoBonusBeatRollsItAtItsEnd() {
        List<LootRef> passes = StationRollPlan.cyclePasses(
                List.of(StationStep.of("Open"), StationStep.of("Strike").withRoll(BEAT)), BONUS, FactorLookup.none());
        assertEquals(2, passes.size());
        assertSame(BEAT, passes.get(0));
        assertSame(BONUS, passes.get(1));
    }

    @Test
    void aBonusBeatRollsTheBonusThereAndNotAgainAtTheEnd() {
        List<LootRef> passes = StationRollPlan.cyclePasses(
                List.of(StationStep.of("Open"), StationStep.of("Payout").withRollBonus(true)), BONUS,
                FactorLookup.none());
        assertEquals(List.of(BONUS), passes);
    }

    @Test
    void aProgramWithNothingToRollRollsNothing() {
        assertEquals(List.of(), StationRollPlan.cyclePasses(List.of(StationStep.of("Open")), null,
                FactorLookup.none()));
    }
}
