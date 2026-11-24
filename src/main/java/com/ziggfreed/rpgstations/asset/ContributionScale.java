package com.ziggfreed.rpgstations.asset;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.codecs.array.ArrayCodec;
import com.ziggfreed.common.factor.FactorCondition;
import com.ziggfreed.common.factor.FactorFormula;

/**
 * The per-action multiplier ladder over an action's {@code Work.PerCycleContributions} amounts:
 * sum {@link #factors} (the shared weighted-term sum), look the result up against {@link #floors},
 * and multiply every per-cycle amount by the reached floor's {@code Scale}. No floor reached (or no
 * ladder authored at all) is the neutral {@code 1.0}. A floor may also ask {@code Conditions} of the
 * worker; one whose bounds fail is passed over, so the worker is held on the next floor down they reach.
 *
 * <p><b>Same {@code {Factors, Floors}} shape, same rules, as a loot roll's own ladder</b>: an
 * absent/empty {@code Factors} resolves the value to {@code 0.0}, a floor's {@code Min}
 * reader-defaults to {@code 0} and a {@code Min <= 0} floor is reachable, and two floors sharing a
 * {@code Min} resolve to the LAST authored one (the validator warns about the duplicate). What
 * differs is only what a floor PAYS: a loot floor grants, this one multiplies.
 *
 * <p><b>The engine PRE-SCALES.</b> The resolved multiplier is applied to each forwarded amount
 * before the cycle-completed event is dispatched, and the multiplier itself rides that event for
 * DISPLAY only. A listener that forgot to multiply therefore cannot under-award, and one that
 * multiplied again cannot over-award - the amount on the event is always the amount to grant.
 *
 * <p><b>One shape, several ladders.</b> {@code Pace.Ladder}, {@code Recipe.Yield.Ladder},
 * {@code Tool.Durability.Ladder} and {@code Recipe.Fallback.CraftingShare.Ladder} author this same
 * {@code {Factors, Floors}} block and resolve it the same way; each multiplies its own leaf (a beat's
 * length, the yield's Scale, the wear, the share) instead of the contribution amounts. The engine's
 * schema keys a definition by class, so the floor's {@code Scale} documentation names every reader.
 *
 * <p>Because any installed mod registers its own factors into the one shared registry, a single
 * authored ladder may name engine {@code hytale:}/{@code rpgstations:} factors AND a third party's
 * own {@code yourmod:} factors side by side.
 *
 * <pre>{@code
 * "ContributionScale": {
 *   "Factors": [ { "Factor": "hytale:tool_quality", "Weight": 10.0 } ],
 *   "Floors":  [ { "Min": 11, "Scale": 1.25 }, { "Min": 33, "Scale": 1.5 } ]
 * }
 * }</pre>
 */
public final class ContributionScale {

    /** The multiplier when no ladder is authored, or no floor is reached (neutral). */
    public static final double NEUTRAL_SCALE = 1.0;

    @Nullable protected FactorFormula.Term[] factors;
    @Nullable protected Floor[] floors;

    public static final BuilderCodec<ContributionScale> CODEC =
            BuilderCodec.builder(ContributionScale.class, ContributionScale::new)
                    .appendInherited(new KeyedCodec<>("Factors",
                                    new ArrayCodec<>(FactorFormula.Term.codec(AssetEditorDataSets.FACTORS),
                                            FactorFormula.Term[]::new), false),
                            (o, v) -> o.factors = v, o -> o.factors, (o, p) -> o.factors = p.factors)
                    .documentation("Weighted factor references SUMMED to the ladder value before the floor lookup; a single-factor ladder is a one-element array, and an empty one resolves to 0.").add()
                    .appendInherited(new KeyedCodec<>("Floors",
                                    new ArrayCodec<>(Floor.CODEC, Floor[]::new), false),
                            (o, v) -> o.floors = v, o -> o.floors, (o, p) -> o.floors = p.floors)
                    .documentation("The multiplier floors; the HIGHEST floor whose Min is reached supplies the multiplier. Empty, or none reached, = the neutral 1.0.").add()
                    .build();

    public ContributionScale() {
    }

    @Nonnull
    public static ContributionScale of(@Nullable FactorFormula.Term[] factors, @Nullable Floor[] floors) {
        ContributionScale c = new ContributionScale();
        c.factors = factors;
        c.floors = floors;
        return c;
    }

    /** The weighted factor terms summed to the ladder value; null/empty resolves to 0. */
    @Nullable
    public FactorFormula.Term[] getFactors() {
        return factors;
    }

    @Nullable
    public Floor[] getFloors() {
        return floors;
    }

    /**
     * One {@code {Min, Scale}} multiplier threshold, with optional {@code Conditions} the worker must also pass for
     * the floor to count as reached: a floor whose bounds fail is passed over, so the worker is held on the next floor
     * down they do reach, the way a soft gate works (a better tool pays its floor only from a level its bound names).
     */
    public static final class Floor {
        @Nullable protected Double min;
        @Nullable protected Double scale;
        @Nullable protected FactorCondition[] conditions;

        public static final BuilderCodec<Floor> CODEC = BuilderCodec.builder(Floor.class, Floor::new)
                .appendInherited(new KeyedCodec<>("Min", Codec.DOUBLE, false),
                        (o, v) -> o.min = v, o -> o.min, (o, p) -> o.min = p.min)
                .documentation("The summed-value threshold this floor requires (inclusive); reader-defaults to 0, and a 0 threshold is reachable (the baseline tier).").add()
                .appendInherited(new KeyedCodec<>("Scale", Codec.DOUBLE, false),
                        (o, v) -> o.scale = v, o -> o.scale, (o, p) -> o.scale = p.scale)
                .documentation("The multiplier this floor supplies while it is the reached one, applied to whatever the ladder sits on: every per-cycle contribution Amount (ContributionScale), a paced beat's length (Pace.Ladder), the yield's Scale (Recipe.Yield.Ladder), the tool wear a cycle or swing drains (Tool.Durability.Ladder), or the crafting share (Recipe.Fallback.CraftingShare.Ladder). Reader-defaults to 1.0 (neutral).")
                .addValidator(CodecWarnValidators.nonNegative("ContributionScale.Floors[].Scale should not be negative.")).add()
                .appendInherited(new KeyedCodec<>("Conditions",
                                new ArrayCodec<>(Conditions.CODEC, FactorCondition[]::new), false),
                        (o, v) -> o.conditions = v, o -> o.conditions, (o, p) -> o.conditions = p.conditions)
                .documentation("Factor bounds the worker must also pass, every one of them, for this floor to count as reached. A floor whose bounds fail is passed over, so the worker is held on the highest floor below it whose Min and bounds they do reach (or the neutral 1.0 when none): a better tool pays its floor only from the reading a bound names. An unregistered factor fails closed, passing the floor over. Unauthored, the floor asks only its Min.").add()
                .build();

        @Nonnull
        public static Floor of(@Nullable Double min, @Nullable Double scale) {
            return of(min, scale, null);
        }

        /** Java-side factory with the floor's own {@code Conditions}. */
        @Nonnull
        public static Floor of(@Nullable Double min, @Nullable Double scale, @Nullable FactorCondition[] conditions) {
            Floor f = new Floor();
            f.min = min;
            f.scale = scale;
            f.conditions = conditions;
            return f;
        }

        /** The bounds the worker must also pass for this floor to count as reached; null or empty asks none. */
        @Nullable
        public FactorCondition[] getConditions() {
            return conditions;
        }

        @Nullable
        public Double getMin() {
            return min;
        }

        @Nullable
        public Double getScale() {
            return scale;
        }

        /** Reader-defaulted threshold (0 when absent or non-finite) - the shared ladder rule. */
        public double effectiveMin() {
            return min != null && Double.isFinite(min) ? min : 0.0;
        }

        /** Reader-defaulted multiplier ({@link #NEUTRAL_SCALE} when absent or non-finite/negative). */
        public double effectiveScale() {
            return scale != null && Double.isFinite(scale) && scale >= 0.0 ? scale : NEUTRAL_SCALE;
        }
    }
}
