# Loot & Factors

The weighted conditional-loot vocabulary, the stat factor provider, and the no-double-counting rule.

Every conditional-loot site in RPG Stations - an action's own `Bonus` group, a step's `Roll` phase, an
extension's appended loot - uses the SAME two building blocks: a **LootRef** (a bag of referenced
lootable tables plus inline rolls) and a **Roll** (one gate-and-payoff unit). Both feed off the SAME
weighted **factor** vocabulary that also drives step iteration counts and enhancement caps.

## LootRef: tables and inline rolls

```json
"Bonus": { "Lootables": ["SawmillFinds"], "Rolls": [ /* inline Roll entries */ ] }
```

`Lootables` references one or more standalone `Server/ZiggfreedCommon/Lootables/<Name>.json` files (a
reusable table of rolls, shareable across stations); `Rolls` authors rolls directly at this site. Both
resolve together when both are present - an action's own inline rolls run alongside every referenced
table's rolls. A referenced table's rolls run in one order: the table's own, then those of every file
that adds to it through `ContributesTo`, then those of every `{Lootable}` extension
([Extending Other Packs](extending-other-packs.md)), and the site's inline rolls last. That is the one
table read every site makes, so a chest, a quest reward or another mod rolling the same table sees the
same rolls a station does. `Yield` (on the action's `Recipe`) decides how much of the thing you made, deterministic
and readable at a glance; `Bonus` decides what ELSE you got, conditional and probabilistic - keeping
those two numbers in separate groups is deliberate, so neither can silently multiply the other.

## Roll: gate + payoff

```json
{
  "Trigger": "Cycle",
  "Conditions": [ { "Factor": "rpgstations:cycle_count", "Min": 3 } ],
  "Chance":    { "Base": 2, "Factors": [ { "Factor": "hytale:tool_power" } ], "Clamp": { "Max": 25 } },
  "Ladder":    { "Factors": [ { "Factor": "hytale:stat", "Param": "YourMod_Luck" },
                               { "Factor": "hytale:stat", "Param": "YourMod_Luck_Woods" } ],
                 "Floors": [ { "Min": 50,  "Grants": { "DropLists": ["SawmillFinds_T1"] } },
                             { "Min": 100, "Grants": { "DropLists": ["SawmillFinds_T2"] },
                               "Cue": "Rare_Find" } ] },
  "Grants":    { "Rewards": [ { "Kind": "rpgstations:output_items", "Params": { "Count": "1.5" } } ] },
  "Cue": "Cue:Trophy"
}
```

the `rpgstations:output_items` reward is fractional: `1.5` hands over one item every time plus a second half the time.

- `Trigger` - `Cycle` (once per completed work cycle) or `Completion` (once, at session stop).
  **Author it on every roll a station rolls**, in a table as much as inline: a roll that names no
  `Trigger` reads as `Default`, the shared loot engine's plain moment, and a station never asks for
  `Default`. It asks for `Cycle` on each completed cycle (a step's `Roll` phase included) and for
  `Completion` at session stop, so an untriggered roll never fires at a station, and the station
  validator warns about one (`LOOT_TRIGGER_NEVER_ASKED`) inline or in a table a station rolls. A table's `Pool`
  names no trigger at all and is drawn on the cycle pass. A site that asks for no particular moment
  (a `Lootable` reward that names no `Trigger`, for one) runs every roll whatever it authors. `Cycle`
  means THE action's cycle-completed moment whatever program shape it runs: an
  action driving the classic convert loop and one running an authored `Steps` program both fire it
  once per completed pass. (The `rpgstations:output_items` reward is the one payload an authored
  program honours only through a `Convert` beat, which is what gives such a program a cycle output
  to add copies of; a program with no `Convert` beat drops it - see the table below.)
- `Conditions` - a hard gate; every entry must pass a bounded factor check before the roll is even
  considered.
- `Chance` - a probabilistic gate over the WHOLE roll (Ladder included):
  `clamp(Base + sum(resolve(factor) * Weight), 0, Clamp.Max)`, rolled once against a uniform
  0-100 sample. A failing Chance means nothing fires, and the Ladder is never even evaluated.
- `Ladder` - an UNCAPPED, summed factor value looked up against a floor list; the HIGHEST reached
  floor's own `Grants` and `Cue` fire (a floor above a factor's "normal" range stays
  reachable via a multi-source stack). Floors are not cumulative: exactly one floor is reached, never
  several.
- `Grants` - the reward vocabulary, below. Top-level `Grants` AND the reached floor's own `Grants` both
  apply when a Ladder is present.
- `Expected` - `true` marks what this roll hands over as the moment's EXPECTED payout, a wage or a
  return the worker is owed, rather than a find. It changes nothing about what the roll pays or
  when (a `Chance` or a `Ladder` still applies); it changes how the station SHOWS it: an expected
  item lands on the plain item row and the produced ledger row, exactly like the cycle's own
  output, while everything else a roll pays stays the gold find row. Default `false`, so every
  table authored before the knob existed reads as it always did; the Sawmill's tables author none.
- `Cue` - a MOMENT ID the station plays at the block. The loot table names the moment; the action's own `Moments` map decides what it sounds like, and a flair overlays that. Well-known ids, a per-step `Step:<ActionId>:<StepId>`, and the open author-defined `Cue:<Your_Name>` namespace all resolve. Played on the rare-find moment
  when the roll HITS. A Ladder floor carries the same leaf for its own tier, so a tiered find
  celebrates per tier and a plain chance roll celebrates on the win with no Ladder involved.

### Worked example: the occasional windfall

The smallest useful roll is a bare `Chance` with a flat `Grants` and no `Ladder` at all - an
occasional surprise on top of whatever the cycle already pays:

```json
{
  "Trigger": "Cycle",
  "Chance": {
    "Base": 2,
    "Factors": [ { "Factor": "hytale:tool_power" } ],
    "Clamp": { "Max": 25 }
  },
  "Grants": { "Rewards": [ { "Kind": "rpgstations:output_items", "Params": { "Count": "1" } } ] }
}
```

Chance resolves to `Base` plus each factor's resolved value times its `Weight` (omitted, so
`1.0`), clamped to `Clamp.Max`. Against the vanilla hatchets, whose Woods gather power runs `0.2` to
`0.5`, that is a real 2.2 to 2.5 percent per cycle. `Clamp.Max` is doing real work even though no
vanilla tool comes near it: a modded tool with an extreme power value would otherwise push a
flavourful proc towards a guarantee, and a cap is cheaper than trusting every future tool.

The Sawmill shipped exactly this roll for a while and then dropped it, which is worth knowing before
you copy it. Its `Bonus` already carried a tool ladder rewarding the same axis, so the windfall added
variance without adding a decision: no authored number changed what a player would do, and the pair
read less clearly than the ladder alone. **Reach for this shape when a station wants an outcome its
ladder genuinely cannot express** - a rare event rather than a smooth curve - and not as a second
opinion about something the ladder already prices.

## The smart-cue rule: a celebration never plays over nothing

A `Cue` is always paired with the `Grants` group authored beside it - the roll's own
top-level `Grants` for the roll-level cue, the floor's own `Grants` for a floor cue:

- **No `Grants` beside it** - a pure cue, played on the hit (or on the floor being reached), exactly
  as written.
- **`Grants` beside it** - played only when applying them actually PRODUCED something: an item a
  referenced drop table's own internal weights really handed over, a command run, an effect applied,
  an the `rpgstations:output_items` reward amount tallied, or a contribution posted.

The case this exists for: a `DropLists` entry points at a native table that carries its own internal
empty weight, so a reached floor regularly grants nothing at all. Without the rule, a jackpot fanfare
fires over an empty hand every time that happens. The two altitudes are judged independently, so a
roll whose command grant landed still celebrates even when its floor's table paid nothing.

A floor carrying ONLY a `Cue` and no `Grants` is a blessed shape, not a mistake - it is the
pure floor cue, a rung that announces itself without paying anything extra. The validator agrees:
`LOOT_LADDER_FLOOR_EMPTY_GRANTS` warns only about a floor authoring NEITHER, since reaching that one
genuinely does nothing. A floor authoring no positive `Min` is likewise legal and engine-honored - it
defaults to `0` and is therefore always reached, making it the ladder's baseline tier, which
`LOOT_LADDER_FLOOR_MISSING_MIN` reports at INFO only, as a confirm-you-meant-a-baseline nudge.

## Grants: the reward vocabulary

| Field | What it grants |
|---|---|
| the `rpgstations:output_items` reward | ADDITIVE items of THIS cycle's own primary output, on top of the deterministic `Yield` quantity - additive, never a multiplier, so the two numbers stay directly comparable. **Fractional**: the whole part is granted every time and the fraction left over is the chance of one more, so `1.5` pays one item always plus a second half the time and averages exactly 1.5 per cycle (a half-step tool tier is therefore authorable on the ladder floor that earns it). Everything the cycle grants is summed before that single resolution, so two rolls paying `0.5` each average one whole item. Only meaningful on a `Cycle` trigger (the validator warns otherwise, and the engine drops it); a stack that cannot fit drops at the station block rather than vanishing, and the count that landed is reported as station output. |
| `Items` | Exact stacks (`{"Item": "...", "Count": N}`, or a `Count`..`CountMax` range), handed straight to the worker: hotbar first, then the backpack, then the ground at the station block when the bag is full. What lands is reported as station output (`StationOutputProducedEvent`), so an item granted this way is countable by any listener and by the `STATION_OUTPUT` objective kind; the shipped `SawmillTrophy` pays its hatchet this way for exactly that reason. |
| `DropLists` | Native `ItemDropList` asset ids, each rolled independently in authored order through the engine's own drop-list roller; every stack a table pays is reported as station output the same way. See [Native Composition](native-composition.md), and the composition note below. |
| `Commands` | Console commands, with `{player}`/`{uuid}`/`{station}`/`{action}`/`{cycles}` placeholders substituted. Runs outside the engine's sight: whatever a command gives is never reported as station output and never counts toward an objective, so a payout that must be countable is authored as `Items`. |
| the `rpgstations:effect` reward | A native EntityEffect applied to the player, id-ref-only (`Params: {Id, DurationMs?}`). See [Native Composition](native-composition.md). |
| the `rpgstations:contribution` reward | A one-shot amount posted verbatim when this roll grants (`Params: {Channel, Param?, Amount}`) - `Cycle` trigger only, and deliberately UNSCALED (never inherits the idle fraction or the action's `ContributionScale`). See [Extension Channels](extension-channels.md). |

`Grants` itself carries four keys: `Items`, `DropLists`, `Commands` and `Rewards`. The three
station-only payouts above are registered reward KINDS inside `Rewards`, never keys of their own.

### One reward vocabulary, three kinds that pay only at a station

The three station kinds are registered once, when the mod starts, into Ziggfreed Common's one shared
reward vocabulary, beside every other kind. So the Asset Editor offers them wherever it offers a reward
kind, and the content audit knows them. They still pay only inside a station's own pass: authored
anywhere else (a quest, a shop, a table a chest rolls) there is no work cycle for them to add to, so
the reward counts as lost, and it is logged where that site reports lost rewards. The quest, achievement, shop and board validators
warn about one authored at their sites.

Two shared kinds behave at a station the way they do everywhere else, which is worth spelling out:

- **A `Lootable` reward** (`{"Kind": "Lootable", "Params": {"Lootable": "<table id>"}}`) rolled at a
  station pays the station kinds inside the table it rolls into the SAME pass, so a nested table can
  add output items, a contribution or an effect, and it reads the SAME factors as the pass: the piece
  on the bench, the cycle count, the session. That makes it the way to roll a table a second time on a
  chance: a roll whose `Chance` reads a stat and whose grant is a `Lootable` reward naming the table
  (with `"Trigger": "Cycle"`) rolls that table again on that share of cycles, every condition in it
  judged as it was the first time. The nested table's rolls answer to no station
  trigger (unless the reward names one in its own `Trigger` param), so a `Completion` roll inside it
  fires on the cycle that rolled it. What the pass can carry still decides: nested under a
  `Completion` roll, output items and contributions drop exactly as they would at the top level.
- **A `Command` reward authored `RunAs: Player`** runs with the worker's own permissions.

## Composing drop tables

A referenced `ItemDropList` is a native asset, so it composes with Hytale's own container vocabulary
rather than anything this mod invents. Two container types do the work:

- **`Droplist`** nests another list by id (`{"Type": "Droplist", "DroplistId": "..."}`), so a shared
  vocabulary can live in one file and be pulled from many tables. Referencing it several times in the
  same container pulls it several times, which is how a richer tier yields more without restating any
  item.
- **`Multiple`** resolves EVERY child independently rather than picking one, and a child's `Weight`
  there is its own PERCENT CHANCE. That is the opposite of `Choice`, where `Weight` is a relative
  pick weight across `RollsMin`..`RollsMax` picks. The shipped sawmill tiers are each a `Multiple`
  combining N `Droplist` pulls of a shared offcut list with their own `Choice` of the tier's headline
  reward.

> **A container tree made only of `Droplist` references fails asset validation** with
> `FAIL: Container must have something to drop!`, and a failed `ItemDropList` takes the whole mod's
> load down with it. The validator does not resolve a cross-asset reference when deciding whether a
> container can produce anything, so **at least one concrete `Single` must sit somewhere in the
> tree**. Every vanilla table that uses a `Droplist` does exactly this - pair the reference with a
> real item entry, which is usually what you wanted anyway (a guaranteed base payout alongside the
> shared roll).

## The factor TERM: the one weighted-sum leaf

Every place a numeric factor is SUMMED - a Chance's `Factors`, a Ladder's `Factors`, a step's
`Repeat.Factors`, an enhancement budget's `Factors`, an action's own `ContributionScale.Factors` - takes
an array of factor terms:

```json
{ "Factor": "hytale:stat", "Param": "YourMod_Luck", "Weight": 1.0 }
```

Composition is ALWAYS a flat weighted sum, `sum(resolve(Factor, Param) * Weight)` - there is
deliberately no expression-tree DSL. `Weight` defaults to 1.0. An unregistered factor id resolves to 0
(fail-closed) rather than throwing, so a Roll referencing a factor from an uninstalled mod just
quietly contributes nothing.

`Condition` is the sibling GATE shape (`{Factor, Param?, Min?, Max?}`) used anywhere a factor value
must pass a bound instead of being summed - a `Requires` gate, a `Roll.Conditions` entry, a
`StationStep.Conditions` entry.

## The stat factor: any native stat works

RPG Stations registers one built-in, mod-agnostic factor id, **`hytale:stat`**. Its `Param` is any
native stat channel id, read straight off the player's live entity stat map - the same modifier-target
read the engine itself already performs:

```json
{ "Factor": "hytale:stat", "Param": "Mana" }
```

`Param` names a registered native `EntityStatType` - a vanilla one such as `Mana`, or any channel
another mod registers. Because this reads the NATIVE stat substrate directly, **any mod that writes a
native stat participates in loot formulas with zero bridge code** - RPG Stations never needs to know
that mod exists, and the `hytale:stat` factor has no allowlist. An id nothing registers cannot be
resolved at all: it contributes nothing to a summed `Factors` array, and it fails a `Conditions`
gate CLOSED, so a formula written for a mod that is not installed stays inert rather than springing
a gate open.

### Item-carried stat bonuses

`Zig_Entity_Stats` is a generic, mod-agnostic native item TAG (not a channel id) any item asset can
author, in the form `"<StatId>:<amount>"` (additive only). It applies an item's tagged stat bonus to
the same native stat channels the `hytale:stat` factor reads, while the item is held - so a tag-stat
tool and a Stamp-enhanced tool compose additively against one formula with no bespoke per-mod parser.

## Do not sum the same source twice

A mod that owns a family of stat channels often ALSO registers a convenience AGGREGATE factor - one id
that resolves to a documented weighted composition of those same channels. The rule is a hard
either-or per formula: **compose the underlying `hytale:stat` channels yourself, OR reference the
aggregate - never both in the same Roll.** Referencing both counts the same source twice, and because
both spellings are legitimate factor ids there is no way for this engine to tell them apart: the ids
differ, so nothing here can detect the overlap for you. It is an authoring discipline, and the factor
family's owner documents which aggregate maps to which channels.

A `LOOT_DUPLICATE_FACTOR` validator INFO catches the narrower, always-wrong case: the SAME
`(Factor, Param)` pair referenced more than once inside one Roll (across its `Conditions`,
`Chance.Factors`, and `Ladder.Factors`). Two `hytale:stat` references with DIFFERENT `Param`s are a
legitimate composition and never fire it:

```json
"Ladder": { "Factors": [
  { "Factor": "hytale:stat", "Param": "YourMod_Luck",       "Weight": 1.0 },
  { "Factor": "hytale:stat", "Param": "YourMod_Luck_Woods", "Weight": 1.0 }
], "Floors": [ /* ... */ ] }
```

## RPG Stations' own built-in factors

Independent of any other mod, RPG Stations registers its own session-scoped factors, plus a handful of
straight native-data reads under the `hytale:` namespace, so its jar-shipped standalone content stays
fully rewarding with nothing else installed: `rpgstations:session_seconds`, `rpgstations:cycle_count`
(cycles completed so far this session), `hytale:tool_power`, `hytale:tool_quality`,
`hytale:tool_item_level`, and `hytale:tool_durability_percent` - the tool-curve set the shipped Sawmill
lootable and its `ContributionScale` both roll against.

The PIECE a session works is in the factors too, separately from whatever the worker holds: the
placed piece a ritual is taking apart, the material a cycle is about to drain. Ziggfreed Common's
item family reads it: `hytale:item_quality` (the quality the stack carries), `hytale:item_level`,
`hytale:item_durability_percent` (an item that never wears reads 100), `hytale:item_match` (`Param` an item
id, a name pattern or a set key such as `ItemTag:Type=Weapon` or `BlockFamily:Hard_Wood`: 1 when the piece
answers it, else 0; and `hytale:held_item` asks the same of the tool in the worker's hand), `hytale:item_stat` (`Param`
a stat id: what the item's own armor, weapon and utility bonuses add to it) and
`ziggfreedcommon:item_stamp_points` (`Param` an optional stat id: the enhancement points stamped on
it). Each answers nothing where the moment has no piece, so a condition on one stays shut; a worn
piece pays less and an enhanced one more through exactly these reads.

---

Previous: [Selection & Output Categories](selection.md) · Next: [Native Composition](native-composition.md)
