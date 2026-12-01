package com.ziggfreed.rpgstations.station;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.ziggfreed.common.loot.FactorLookup;
import com.ziggfreed.common.loot.LootEngine;
import com.ziggfreed.common.loot.LootPool;
import com.ziggfreed.common.loot.LootRef;
import com.ziggfreed.common.loot.Roll;
import com.ziggfreed.rpgstations.asset.StationStep;
import com.ziggfreed.rpgstations.loot.StationLootEngine;

/**
 * The loot passes ONE cycle of an action rolls for one worker, read from the program the cycle runs by the rules the
 * dispatch itself applies, so the station page reads the tables a real ritual will roll and never a list of its own:
 * <ul>
 *   <li>an action with no authored steps runs the implicit program, whose one Roll phase rolls the action's
 *       effective Bonus;</li>
 *   <li>an authored program rolls, for each beat that is not skipped ({@code SkipWhen}, the same gate the registry
 *       asks as a beat begins; {@code Conditions}, whose failure ends the walk), that beat's own {@code Roll} once per
 *       iteration it repeats ({@link StationStepDecisions#resolveRepeatCount}), and the Bonus once per iteration of a
 *       beat that authors {@code RollBonus}; a program with no such beat rolls the Bonus once at its completion
 *       ({@link StationStepDecisions#programRollsBonusAtBeat}).</li>
 * </ul>
 * Every pass asks the {@code Cycle} trigger of its own table and draws on its own samples, so the passes read together
 * (their rolls and pools joined) answer exactly as the passes read one by one.
 */
final class StationRollPlan {

    private StationRollPlan() {
    }

    /**
     * The loot refs one cycle rolls, in order, one entry per pass.
     *
     * @param steps the action's EFFECTIVE program steps ({@code StationService.effectiveProgramSteps}); empty runs the
     *              implicit program
     * @param bonus the action's effective Bonus
     */
    @Nonnull
    static List<LootRef> cyclePasses(@Nonnull List<StationStep> steps, @Nullable LootRef bonus,
            @Nonnull FactorLookup lookup) {
        List<LootRef> passes = new ArrayList<>();
        if (steps.isEmpty()) {
            addIfRolls(passes, bonus);
            return passes;
        }
        for (StationStep step : steps) {
            if (step == null) {
                continue;
            }
            if (step.getSkipWhen() != null && StationGates.passes(step.getSkipWhen(), lookup)) {
                continue;
            }
            StationStepDecisions.ConditionOutcome outcome = StationStepDecisions.resolveConditionOutcome(
                    step.getConditions(), step.getOnConditionFail(), lookup);
            if (outcome == StationStepDecisions.ConditionOutcome.SKIP) {
                continue;
            }
            if (outcome == StationStepDecisions.ConditionOutcome.FAIL) {
                return passes;
            }
            double contribution = StationStepDecisions.repeatFactorContribution(step.getRepeat(), lookup::resolve);
            int iterations = StationStepDecisions.resolveRepeatCount(step.getRepeat(), contribution);
            for (int i = 0; i < iterations; i++) {
                addIfRolls(passes, step.getRoll());
                if (step.effectiveRollBonus()) {
                    addIfRolls(passes, bonus);
                }
            }
        }
        if (!StationStepDecisions.programRollsBonusAtBeat(steps)) {
            addIfRolls(passes, bonus);
        }
        return passes;
    }

    /** The tables {@code passes} roll, their rolls and pools joined in pass order. */
    @Nonnull
    static LootEngine.Resolved resolveAll(@Nonnull List<LootRef> passes) {
        List<Roll> rolls = new ArrayList<>();
        List<LootPool> pools = new ArrayList<>();
        for (LootRef ref : passes) {
            LootEngine.Resolved one = StationLootEngine.resolve(ref);
            rolls.addAll(one.rolls());
            pools.addAll(one.pools());
        }
        return new LootEngine.Resolved(rolls, pools);
    }

    private static void addIfRolls(@Nonnull List<LootRef> passes, @Nullable LootRef ref) {
        if (ref != null && !ref.isEmpty()) {
            passes.add(ref);
        }
    }
}
