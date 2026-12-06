package com.ziggfreed.rpgstations.station;

import java.util.Map;
import java.util.function.BiFunction;

import org.junit.jupiter.api.Test;

import com.ziggfreed.common.factor.FactorCondition;
import com.ziggfreed.common.factor.FactorFormula;
import com.ziggfreed.rpgstations.asset.ContributionScale;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The PURE {@link ContributionScaling} resolution: an action's {@code ContributionScale} ladder into
 * ONE multiplier, over the same {@code loot.FactorLadder} core every other ladder uses. Fixture
 * factors and thresholds are authored by this test.
 */
public class ContributionScalingTest {

    /** A factor lookup over an authored {@code factorId -> value} table; anything absent is unresolvable. */
    private static BiFunction<String, String, Double> lookup(Map<String, Double> values) {
        return (factorId, param) -> values.get(factorId);
    }

    private static ContributionScale scale(FactorFormula.Term[] factors, ContributionScale.Floor... floors) {
        return ContributionScale.of(factors, floors);
    }

    private static final FactorFormula.Term AXIS = FactorFormula.Term.of("fixture:axis", null, 1.0);

    // ==================== The neutral cases ====================

    @Test
    void nullLadder_isTheNeutralMultiplier() {
        assertEquals(ContributionScale.NEUTRAL_SCALE,
                ContributionScaling.multiplier(null, lookup(Map.of("fixture:axis", 99.0))));
    }

    @Test
    void ladderWithNoFloors_isTheNeutralMultiplier() {
        assertEquals(ContributionScale.NEUTRAL_SCALE,
                ContributionScaling.multiplier(scale(new FactorFormula.Term[] {AXIS}),
                        lookup(Map.of("fixture:axis", 99.0))));
    }

    @Test
    void noFloorReached_isTheNeutralMultiplier() {
        ContributionScale s = scale(new FactorFormula.Term[] {AXIS}, ContributionScale.Floor.of(10.0, 3.0));
        assertEquals(ContributionScale.NEUTRAL_SCALE,
                ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 4.0))));
    }

    // ==================== The ladder itself ====================

    @Test
    void theHighestReachedFloorSuppliesTheMultiplier() {
        ContributionScale s = scale(new FactorFormula.Term[] {AXIS},
                ContributionScale.Floor.of(10.0, 2.0),
                ContributionScale.Floor.of(20.0, 3.0),
                ContributionScale.Floor.of(30.0, 4.0));

        assertEquals(2.0, ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 10.0))));
        assertEquals(2.0, ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 19.9))));
        assertEquals(3.0, ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 25.0))));
        assertEquals(4.0, ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 500.0))),
                "the ladder is uncapped at the top");
    }

    @Test
    void floorsAreNotCumulative_theHighestOneWinsOutright() {
        ContributionScale s = scale(new FactorFormula.Term[] {AXIS},
                ContributionScale.Floor.of(1.0, 2.0),
                ContributionScale.Floor.of(2.0, 3.0));
        assertEquals(3.0, ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 5.0))),
                "3.0, not 2.0 x 3.0");
    }

    @Test
    void factorsAreSummedWithTheirWeightsBeforeTheFloorLookup() {
        ContributionScale s = scale(new FactorFormula.Term[] {
                        FactorFormula.Term.of("fixture:quality", null, 10.0),
                        FactorFormula.Term.of("fixture:power", null, 1.0)},
                ContributionScale.Floor.of(11.0, 2.5));
        // 1 x 10.0 + 0.5 x 1.0 = 10.5, one rung short.
        assertEquals(ContributionScale.NEUTRAL_SCALE, ContributionScaling.multiplier(s,
                lookup(Map.of("fixture:quality", 1.0, "fixture:power", 0.5))));
        // 1 x 10.0 + 1.5 x 1.0 = 11.5, over the threshold.
        assertEquals(2.5, ContributionScaling.multiplier(s,
                lookup(Map.of("fixture:quality", 1.0, "fixture:power", 1.5))));
    }

    @Test
    void anUnresolvableFactorContributesZero_soAMissingProviderNeverInflatesTheMultiplier() {
        ContributionScale s = scale(new FactorFormula.Term[] {AXIS}, ContributionScale.Floor.of(1.0, 5.0));
        assertEquals(ContributionScale.NEUTRAL_SCALE, ContributionScaling.multiplier(s, lookup(Map.of())));
    }

    @Test
    void aZeroMinFloorIsReachable_soABaselineTierIsAuthorable() {
        ContributionScale s = scale(null, ContributionScale.Floor.of(0.0, 1.5));
        assertEquals(1.5, ContributionScaling.multiplier(s, lookup(Map.of())),
                "an absent Factors array resolves the ladder value to 0, which reaches a Min-0 floor");
    }

    @Test
    void equalMinFloors_resolveToTheLastAuthoredOne() {
        ContributionScale s = scale(new FactorFormula.Term[] {AXIS},
                ContributionScale.Floor.of(5.0, 2.0),
                ContributionScale.Floor.of(5.0, 7.0));
        assertEquals(7.0, ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 5.0))),
                "the shared later-wins rule (the validator warns about the duplicate)");
    }

    @Test
    void aFloorAuthoringNoScale_isTheNeutralMultiplierRatherThanZero() {
        ContributionScale s = scale(new FactorFormula.Term[] {AXIS}, ContributionScale.Floor.of(1.0, null));
        assertEquals(ContributionScale.NEUTRAL_SCALE,
                ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 5.0))));
    }

    // ==================== A floor's own Conditions (the soft gate) ====================

    private static final FactorCondition[] SKILL_AT_LEAST_10 = {FactorCondition.of("fixture:skill", null, 10.0, null)};
    private static final FactorCondition[] SKILL_AT_LEAST_25 = {FactorCondition.of("fixture:skill", null, 25.0, null)};

    @Test
    void aFloorWhoseConditionsFail_isPassedOverForTheNextFloorDownTheWorkerReaches() {
        ContributionScale s = scale(new FactorFormula.Term[] {AXIS},
                ContributionScale.Floor.of(10.0, 1.5, SKILL_AT_LEAST_10),
                ContributionScale.Floor.of(20.0, 2.0, SKILL_AT_LEAST_25));

        assertEquals(2.0, ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 25.0, "fixture:skill", 30.0))));
        assertEquals(1.5, ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 25.0, "fixture:skill", 12.0))),
                "the top floor's value is reached but its bound is not, so the floor below pays");
        assertEquals(ContributionScale.NEUTRAL_SCALE,
                ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 25.0, "fixture:skill", 5.0))),
                "no floor's bound passes, so the ladder is neutral");
    }

    @Test
    void anUnanswerableConditionFailsClosed_soAFloorAskingAnUnknownReadingIsNeverReached() {
        ContributionScale s = scale(new FactorFormula.Term[] {AXIS},
                ContributionScale.Floor.of(1.0, 3.0, SKILL_AT_LEAST_10));
        assertEquals(ContributionScale.NEUTRAL_SCALE,
                ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 5.0))));
    }

    @Test
    void aFloorAskingNoConditions_asksOnlyItsMin() {
        ContributionScale s = scale(new FactorFormula.Term[] {AXIS},
                ContributionScale.Floor.of(1.0, 3.0, new FactorCondition[0]));
        assertEquals(3.0, ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 5.0))));
    }

    @Test
    void aNullHoleInTheFloorsArray_canNeverWin() {
        ContributionScale s = ContributionScale.of(new FactorFormula.Term[] {AXIS},
                new ContributionScale.Floor[] {ContributionScale.Floor.of(1.0, 2.0), null});
        assertEquals(2.0, ContributionScaling.multiplier(s, lookup(Map.of("fixture:axis", 99.0))));
    }
}
