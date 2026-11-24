# Actions & Step Programs

Phases, beats, Repeat, Duration, and the fixed step execution order.

## Actions

A station's `Actions` is an ORDERED array of `ActionDef` entries - the authored order IS the selection
priority, so the first entry whose `Select` matches the held or placed material runs. Each entry is
**self-contained**: `Id`, `Ref`, `Label`, `Select`, `Requires`, `Tool`, `Recipe`, `Work`, `Custody`,
`Anchors`, `Steps`, `Bonus`, `ContributionScale`, `Worker` (`Hold`/`Camera`/`Animation`/`Puppet`), and
`Moments` (an open `momentId -> Presentation` map). Nothing here is inherited from the station or from a sibling action -
a station-level `Requires` gate is the only exception, and even that ANDs with the action's own rather
than supplying it.

The Anvil's two actions - `Convert` (sharpen a bar) and `Enhance` (roll stats onto a placed weapon) -
each fully author their own groups, including their own `Tool`/`Worker`:

```json
"Actions": [
  {
    "Id": "Convert",
    "Select": { "ResourceTypeId": "Metal_Bars" },
    "Custody": { "MaxQuantity": 100, "States": { "Empty": "Default", "Loaded": "BarsPlaced" } },
    "Work": { "CycleMs": 3800,
              "PerCycleContributions": [ { "Channel": "yourmod:craft_quality", "Param": "IRON", "Amount": 6.0 } ] },
    "Recipe": { "Conversions": [ /* ...one entry per metal... */ ] }
  },
  {
    "Id": "Enhance",
    "Select": { "Function": "Weapon" },
    "Custody": { "MaxQuantity": 1, "Input": { "Function": "Weapon" },
                 "States": { "Empty": "Default", "Loaded": "WeaponPlaced" } },
    "Work": { "CycleMs": 600, "Looping": false,
              "PerCycleContributions": [ { "Channel": "yourmod:craft_quality", "Param": "IRON", "Amount": 25.0 } ] },
    "Steps": [ /* the ritual - see below */ ]
  }
]
```

A field authored twice across sibling actions (like `Tool` above, omitted from both because neither
needs a tool gate) is never shared between them - repeat it on every action that needs it. There is no
station-level group to fall back to.

### Diegetic selection

Which action a session runs is picked by **what the player is holding** (or by a loaded custody claim,
which always commits to its own action rather than being re-selected), IN AUTHORED ORDER. Each action's
`Select` is an `ActionInput` matcher: `ItemId`, `ResourceTypeId`, native item `Tags`, a
**functional** route - `Function: "Weapon"|"Armor"|"Tool"`, tested against the held item's live shape -
or a **quality** route - `Quality: ["Rare", "Epic"]`, any of the native item quality ids, read off the
held stack and matched without regard to case (a pack's own quality tier works the same). In the
in-game Asset Editor each `Quality` entry offers a pick list of the qualities the server has loaded;
a file written by hand still loads whatever it names, and the validator's `QUALITY_UNKNOWN` points
out an id no loaded quality answers to. A
match is ANY route satisfied; an ABSENT `Select` matches any context (its custody acceptance derives
from its own `Recipe` inputs instead) - the validator flags an unreachable catch-all authored before a
more specific action.

### Standalone actions and Ref

An action can also live in its own reusable file, `Server/RpgStations/Actions/<Name>.json` (an
`ActionAsset`, id = lowercased filename) - the EXACT same field set an inline action body carries. A
station attaches it by naming it on `Ref`:

```json
"Actions": [ { "Id": "Prep", "Ref": "PrepFish" } ]
```

Any OTHER group authored alongside `Ref` on that same entry overlays the referenced action group-wise
(referenced action -> inline overlay, whole-group replace). A dangling `Ref` is a validator finding and
denies the engage gracefully rather than throwing. Native `Parent` BETWEEN `ActionAsset`s is the
"author only the delta" reuse route between two standalone actions - a different axis from `Ref`, which
is the per-station *attachment* route.

## The implicit program

An action with no authored `Steps` gets the classic convert loop for free: one implicit step running
Convert -> Roll -> Presentation, where the `Convert` phase runs the action's `Recipe` (it selects the
row, consumes its inputs and produces its outputs). This is exactly what every plain single-purpose
station (a Sawmill authoring one `Mill` action and no `Steps` on it) runs, and it is byte-identical
behavior to a hand-authored one-step program carrying a `Convert` beat.

An action's `Pace` reaches the classic loop too: its resolved scale (the action's ladder times every
matching extension's, held in the action's `Clamp`, times every `Stretch`) multiplies the loop's own
interval, `Work.CycleMs` or the running row's `DurationMs`, read for the worker each cycle and for the
first cycle at engage. Idle practice and an unattended settle keep the authored interval.

## Per-worker settings on one action

One action can work differently for different workers without a second action: each of these knobs
reads the WORKER's factors (a talent of theirs, a stat their gear carries), and each reads exactly as
authored when its factor is unknown, cannot be answered, there is nobody working, or the work is an
[unattended settle](unattended-work.md). A station whose content authors none of them behaves
exactly as before. Because it is still the one action, a pile anyone loaded is the same pile for
everyone, and a worker whose settings change mid-pile simply works it the new way.

| Knob | Shape | What the worker's reading changes |
|---|---|---|
| `Recipe.Batch` | the `Repeat` shape: a fixed `Times`, or `Min` plus weighted `Factors`, held in `Max` | How many conversions one cycle runs: the classic loop's batch, and the default of every `Convert` beat. Every conversion of a batch is the ONE matched row run again, so each takes its own input of the very item, family or tag that row converts and never another material (two logs of the species the cycle saws, never a second species beside it in the pile). A cycle runs as many as the source can feed and the outputs fit, never fewer than one; the `Bonus` still rolls once a cycle. A settle runs the authored count. |
| `Convert.Batch` | the `Repeat` shape | The same, for one `Convert` beat; it wins over `Recipe.Batch`. |
| `Recipe.Yield.Ladder` | a ladder (`Factors`, `Floors` of `{Min, Scale}`) | Multiplies `Yield.Scale` before the floor to a whole item and the clamps, so the one-item floor still holds: a line of one stays one. |
| `Tool.Durability.Ladder` | a ladder | Multiplies both wear drains (`PerSwing`, `PerCycle`), read at engage and again each completed cycle. A fractional drain pays its whole part and the fraction as the chance of one point more. |
| `Recipe.Fallback.CraftingShare.PreferWhen`, `EssenceOnly.PreferWhen` | a `Requires` block | When it passes for the worker, that fallback route is tried BEFORE the authored and derived rows (the share first, then the essence-only route), still one row, still checked for room. A preferred route that does not apply to the piece leaves the usual order. These are independent leaves, one per route, never a mode. |
| `Recipe.Fallback.CraftingShare.Ladder` | a ladder | Multiplies `Share` wherever the share route runs, held at a whole share. |
| a step's `SkipWhen` | a `Requires` block | When it passes as the beat begins, the whole beat is skipped (see the step record below). |

A ladder here is the same `{Factors, Floors}` shape `Pace.Ladder` and `ContributionScale` use: the
factors are summed, the highest floor the sum reaches supplies its `Scale`, and no floor reached is 1.
A floor may also carry `Conditions` (factor bounds, every one of which the worker must pass): a floor
whose bounds fail is passed over, so the worker is held on the next floor down they do reach. That is
how a better tool pays its floor only from a reading the bound names, such as
`{ "Min": 22, "Scale": 2.0, "Conditions": [ { "Factor": "yourmod:craft_rank", "Min": 25 } ] }`.
A gate here passes only on a clear pass, so author it opt-in: a technique turns ON for the worker the
gate names (`Min: 1` on their reading), and everyone else, and every server where the reading is
unknown, runs the action as authored.

```json
"Recipe": {
  "Batch": { "Min": 1, "Max": 2,
             "Factors": [ { "Factor": "yourmod:double_cut", "Weight": 1 } ] },
  "Yield": { "Ladder": { "Factors": [ { "Factor": "yourmod:careful_hands" } ],
                         "Floors": [ { "Min": 1, "Scale": 0.5 } ] } }
},
"Tool": { "Durability": { "PerCycle": 1,
  "Ladder": { "Factors": [ { "Factor": "yourmod:double_cut" } ], "Floors": [ { "Min": 1, "Scale": 2 } ] } } }
```

A pack tunes another pack's action with the same leaves, through an extension's `Recipe`, `Tool`,
`Work` and `StepOverlays` overlays: see [Extending Other Packs](extending-other-packs.md).

## Recipe rows: ingredient routes, tiers, and exact sets

A `Recipe.Conversions` row's `Input`/`Output` are arrays of the one `Ingredient` leaf. An **input**
entry names its material through AT MOST one of three routes, or none at all:

| Route | Matches | Example |
|---|---|---|
| `ItemId` | exactly that item | `{ "ItemId": "Food_Fish_Raw", "Quantity": 1 }` |
| `ResourceTypeId` | any item of that native resource family | `{ "ResourceTypeId": "Fuel", "Quantity": 3 }` |
| `Tags` | any item carrying the named native tags | `{ "Tags": { "Type": ["Ingredient"] }, "Quantity": 2 }` |
| *(none)* | **any placed material** (match-any) | `{ "Quantity": 3 }` |

`Tags` is the same tag map an action's `Select` and a socket's `Match` use: each family key lists
accepted values, and an EMPTY value list (`{ "Raw": [] }`) matches on the family key's presence
alone - the single-native-tag form. An **output** entry is always an exact `ItemId`.

A **match-any** input is a statement about the station's own placed pile ("whatever is in the pot"),
so it draws only from [custody](custody-and-placed-display.md) - a station without custody can never
run such a row, and the validator says so. Each input can also carry its own `Socket`, so one row
draws meat from the meat rack and greens from the basket.

Two optional knobs order and sharpen a multi-row recipe:

- **`Tier`** (int, default 0): the scan tries lower tiers first, and keeps AUTHORED ORDER inside a
  tier - author no `Tier` anywhere and the file's own order is exactly the scan order, as always.
  Conversions derived from native recipes run at tier 1, so any hand-written row outranks the
  derived block with no authoring at all; give a row an explicit `Tier` to place it on either side.
- **`IsExactSet`** (bool, default false): the row matches only while the pile(s) its inputs draw
  from hold NOTHING beyond those inputs - "exactly 2 meat and 1 vegetable in the pot". Extra
  quantity or a foreign item in a drawn pile skips the row (the scan falls through to the next,
  typically looser, one); material in sockets the row does not draw from never blocks it.

The readable convention: author exact-set rows FIRST and the match-any fallback LAST (or on a
higher tier), so the file reads in the order it resolves. The validator nudges toward that shape
with two informational findings and never reorders anything itself:

```json
"Conversions": [
  { "IsExactSet": true,
    "Input":  [ { "ResourceTypeId": "Meat", "Quantity": 2, "Socket": "Ingredients" },
                { "ResourceTypeId": "Vegetable", "Quantity": 1, "Socket": "Ingredients" } ],
    "Output": [ { "ItemId": "Food_Kebab_Meat" } ] },
  { "Tier": 1,
    "Input":  [ { "Quantity": 3, "Socket": "Ingredients" } ],
    "Output": [ { "ItemId": "Food_Stew" } ] }
]
```

Exactly these ingredients make the kebab; anything else in the pot falls through to the match-any
stew row on the next tier.

## Doneness: the ready window on produced output

When a batch lands in a [custody pile](custody-and-placed-display.md) (a `Produce` phase with
`To: "Custody"`, or an [unattended settle](unattended-work.md)'s output), an optional `Doneness`
group gives that batch ONE unambiguous window: it
sits **Ready** to collect for `ReadyMs`, then - if nobody gathered it - collapses once to the
authored `Overdone` items.

```json
"Recipe": {
  "Doneness": { "ReadyMs": 120000,
                "Overdone": [ { "ItemId": "Ingredient_Charcoal", "Quantity": 1 } ] },
  "Conversions": [ ... ]
}
```

- **Two altitudes, per-leaf precedence.** `Recipe.Doneness` is the default every conversion row
  inherits (rows derived from native recipes included); a row's own `Doneness` wins per leaf, so a
  row authoring only `ReadyMs` still inherits the recipe's `Overdone`. No `Doneness` anywhere =
  deterministic output exactly as before - nothing waits, nothing degrades.
- **The clock is world GAME time, never wall clock.** Game time stands still while the server is
  down, so an outage cooks and burns nothing: a stew ten seconds from done at shutdown is still ten
  seconds from done at the next boot.
- **The window is lazy.** Nothing ticks it; it settles at the moments someone (or something)
  already touches the stash - a press at the station, a press-F retrieval, the working session's
  own heartbeat, or the [unattended pass](unattended-work.md)'s visit. Expiry is boundary-exact:
  elapsed equal to `ReadyMs` settles.
- **Each batch re-stamps the clock.** Every committed custody produce counts one batch and restarts
  the window ("stirring the pot"), so an actively producing session never burns its own pile
  mid-work; the window runs out only once production stops for `ReadyMs`.
- **The whole pile burns together.** At expiry the windowed pile's counted contents are REPLACED by
  the `Overdone` entries, each entry's `Quantity` scaled by the number of batches produced into the
  window - three stew batches over one window become three servings of charcoal. Anything else
  sitting in that pile collapses with it; other sockets' piles are never touched, and the pile
  keeps its owner. `Overdone` entries follow the output rule: exact `ItemId` only.
- **`ReadyMs` without `Overdone` is legal** and purely presentational: the Ready look and moment
  play, and the output simply waits forever. `Overdone` without a reachable `ReadyMs` never opens a
  window (the validator warns).
- **The batch belongs to the world.** A session stop leaves an open window's pile standing with its
  clock running - gather it with press-F on its display prop, or find it overdone later. Gathering
  before expiry ends the window; the block state resets per what remains.

Two `Custody.States` leaves and two `Moments` ids pair with the window: `States.Ready` /
`States.Overdone` (see [Custody & the placed display](custody-and-placed-display.md)) and the
`Ready` / `Overdone` moment ids, authorable in the action's `Moments` map (and overlayable by
flairs) like any other cue.

## The step record

An authored program is an ordered array of `StationStep`s. Every field on a step is nullable; a step
composes any combination of independent **phase groups** plus a handful of base fields that apply to
every step regardless of which phases it authors.

| Field | What it does |
|---|---|
| `Id` | Unique within one action's `Steps`; required whenever another step or an extension insertion anchors on it. |
| `Conditions` / `OnConditionFail` | A gate re-checked at each iteration entry. A failing check either `Result:"Skip"`s (no-op, continue) or `Result:"Fail"`s (default); `Goto` jumps to another step's Id on a passing/skipping result. |
| `SkipWhen` | A `Requires` block asked of the worker as the beat BEGINS (never on a hold or walk resuming, never on a later iteration): when it passes, the whole beat is skipped (no phase, no cue, no hold) and the program moves on. When it fails, cannot be answered or asks nothing, the beat runs as authored. It is the opposite of `Conditions`, which runs a beat only while they pass, and it is how one worker's technique leaves out a beat everyone else keeps. An extension sets it on a beat it does not own through `StepOverlays`. |
| `Repeat` | A fixed `Times`, or a factor-resolved `{Min,Max,Factors}` range, resolved once at step entry. |
| `Duration` | `{Ms}` - a post-phase hold; the puppet's prop/clip and any presentation persist across the hold. |
| `Puppet` | A per-step `{Clip?, ClipMs?, Prop?}` override for the moment-to-moment animation/held item, played once at iteration entry. `ClipMs` makes the clip a gesture: once it has played that long, the double goes back to the action's own loop clip (`Worker.Animation.EmoteId`) instead of holding the gesture's last frame until the next beat. It is not paced, since an animation runs at its own speed. |
| `Presentation` | A sound/particle/etc. cue played once at iteration entry. |
| `Walk` | Move the puppet to a named anchor. See [Multi-Station Programs](multi-station-programs.md). |
| `Consume` | `{Items: [Ingredient...], From: Inventory\|Custody, Socket?}` - drain from the player's backpack or the block's placed-input claim; all-or-nothing across the whole `Items` list. On a Custody route, `Socket` (and a per-entry `Socket` on any `Items` entry, which wins) names the [custody socket](custody-and-placed-display.md) to draw from; absent = the first Item socket. A Custody route never takes a single-item socket's piece carrying metadata no mod declared disposable: the step stops as if the piece were missing. |
| `Stamp` | The enhance-commit phase (reagents, durability, stat rolls). See [Enhancement & Stamp](enhancement-and-stamp.md). |
| `Convert` | `{Enabled?, Batch?}` - run the action's `Recipe` at this beat: the matched row is selected exactly as the classic loop selects one (authored rows, derived rows, then the fallback routes, a route the worker prefers first), its inputs are consumed (from custody when the action authors `Custody`, else the inventory), `Recipe.Yield` is applied and its outputs are produced to the inventory as ordinary rows. `Batch` runs the row several times at once (see Per-worker settings above). Authoring the group turns it on. A program with a `Convert` beat has a cycle output for an `rpgstations:output_items` grant to add to. |
| `Produce` | `{Items: [Ingredient...], To: Inventory\|Custody, Socket?}` - grant to the backpack, or deposit into a custody claim (the primary station's or a claimed anchor's). On a Custody route, `Socket`/per-entry `Socket` names the receiving [custody socket](custody-and-placed-display.md); absent = the first Item socket, and the receiving pile belongs to whoever did the work. |
| `Roll` | A `LootRef` - the same weighted loot vocabulary an action's own `Bonus` group uses. See [Loot & Factors](loot-and-factors.md). |
| `RollBonus` | `true` rolls the action's own `Bonus` (its tables and rolls plus every matching extension's) at this beat, once per iteration, instead of once when the program completes. Default false. |
| `Commands` | Console commands run with the usual placeholder substitutions. |
| `IsWork` | Does this step count as WORK at its `At`-anchor block (driving that block's `Custody.States.Working` look)? Defaults to true for a switched-on `Convert` step or a `Consume`+`Produce` convert step, false otherwise - author it explicitly true on a pure beat that IS the work. |
| `State` | A block `State.Definitions` name this work beat holds its `At` block in INSTEAD of the custody's `Working` name: a deeper look for a later beat of one ritual (a table that glows brighter as the ritual reaches its peak). It needs the custody's `States` group (the resting look is read off it), applies on a work step only, and must exist in the block's own definitions. The block re-flips in place from one beat's name to the next, never through the resting look between. Absent, a work step wears `Working`. |
| `Display` | A per-beat overlay on the worked piece's prop (the socket a ritual queue is working, else the first socket that shows one): the same `{Offset, Scale, Rotation, Animated}` leaves as [`Custody.Display`](custody-and-placed-display.md), each one authored here replacing the socket's own for this beat, so a beat can lift the piece, set it turning or enlarge it. The prop is respawned with the overlay at iteration entry and keeps it until another beat overlays it or the piece leaves. |
| `Paced` | `true` lets the action's `Pace` scale this step: its `Duration.Ms`, and the `DelayMs` and each burst's `DurationSeconds` of its own presentation, are multiplied by the resolved pace (the ladders' product inside the action's `Clamp` and any extension's narrower one, times every `Pace.Stretch` in play). Default false: the beat keeps its authored length whatever the pace. |

### Execution order

Every step iteration runs the SAME fixed order, regardless of which phases it authors:

```
SkipWhen (as the beat begins) -> Conditions gate -> Walk -> the block state (Working, or the step's own State) and the step's
  Display overlay on the worked piece -> Consume -> Stamp -> Convert -> Produce -> Roll
  -> the action's Bonus pass (on a RollBonus beat) -> Commands
  -> Presentation / Puppet clip (fire at iteration entry)
  -> Duration hold (suspend; stretched by the pace on a Paced beat)
  -> next iteration or next step
```

A `Convert` beat consumes the piece and drops its prop before its own entry cues fire, so a cue on
that beat aimed at the piece (`Presentation.Target: "Display"`) plays where the piece stood.

A step combining `Consume` and `Produce` in the same step is an **atomic transform** - there is no
window where inputs are consumed but nothing has been produced yet. When a program deliberately needs
to split consuming and producing across a delay or a walk (the fish exemplar splits "place raw fish"
from "harvest cooked fish" across a 2.5-second cook), the engine's iteration refund ledger covers the
gap: an iteration that consumed inputs but stopped before its matching `Produce` committed (session
stopped mid-walk, damage interrupt, disconnect) refunds that iteration's consumed tally when the
session stops.

### Pure beats

A step authoring NO phase group at all is a pure **beat** - just a hold, a clip, and a presentation
cue. The Anvil's hammer-strike ritual is three beats followed by the stamp:

```json
"Steps": [
  { "Id": "strike1", "Duration": { "Ms": 650 }, "Puppet": { "Clip": "Your_Hammer_Emote" },
    "Presentation": { "Sounds": ["SFX_Metal_Hit"], "Particles": [ { "SystemId": "Block_Gem_Sparks" } ] } },
  { "Id": "strike2", "Duration": { "Ms": 650 }, "Puppet": { "Clip": "Your_Hammer_Emote" },
    "Presentation": { "Sounds": ["SFX_Metal_Hit"], "Particles": [ { "SystemId": "Block_Gem_Sparks" } ] } },
  { "Id": "settle",  "Duration": { "Ms": 900 } },
  { "Id": "stamp",   "Duration": { "Ms": 800 }, "Puppet": { "Prop": { "Source": "None" } },
    "Stamp": { /* ...see Enhancement & Stamp... */ },
    "Presentation": { "Sounds": ["SFX_Chest_Legendary_FirstOpen_Player"], "Particles": [ { "SystemId": "Block_Gem_Sparks" } ] } }
]
```

The `stamp` step's own `Puppet.Prop.Source: "None"` empties the puppet's hands for the enchant-flourish
beat (it authors a Prop override but no Clip, so no hammer swing fires on it), and its 800ms `Duration`
is the post-stamp flourish hold - the ritual visibly pauses with empty hands after the stat roll
commits, before the session completes.

### The Consume-inside-Repeat footgun

A step that both `Consume`s AND authors a `Repeat` count re-runs its Consume phase on **every**
iteration - a step meant to consume ONE input then perform several repeated beats over it will
over-drain the source. Split it: a one-shot step with `Consume` and no `Repeat`, followed by a
separate pure-beat step with `Repeat` and no `Consume`:

```json
{ "Id": "Load",  "Consume": { "Items": [{ "ResourceTypeId": "Fish", "Quantity": 1 }], "From": "Custody" } },
{ "Id": "Scale", "Repeat": { "Times": 3 }, "Duration": { "Ms": 600 },
  "Puppet": { "Clip": "RPG_Emote_Knife" }, "Presentation": { "Sounds": ["SFX_Daggers_T1_Slash_Impact"] } }
```

This is the exact shape the fish-preparation exemplar uses (three knife scrapes over one loaded fish,
not three consumed fish) - see [Multi-Station Programs](multi-station-programs.md) for the full
program.

### Repeat-while-inputs

There is no separate "repeat while inputs remain" flag. A repeating action (`Work.Looping: true`, the
default) whose `Consume` phase finds insufficient inputs at its source simply ends the session
gracefully once none remain - the session summary shows the completed totals, and custody auto-returns
everywhere. A **non-repeating** program (`Work.Looping: false`, the Anvil's `Enhance` ritual shape)
completes the whole session after one program run instead of looping, and gets an instant first
dispatch - no cycle-cadence latency eaten before its one and only cycle.

### The session row

While a session runs, the worker's row for the station on the shared activity panel shows its
progress. A program of `Steps` fills it by steps: empty as the program starts, then, each time a
step starts its `Duration` hold or its `Walk`, the share of the program's steps already behind it,
and full once the last step ends, when the row's cycle count goes up by one. Every pass starts the
bar over, so a looping program or a ritual queue (`Work.Queue`) fills it once per pass. A `Repeat` step counts as one step
whatever its iterations, and a step with no hold passes in the same instant as the next. An action
with no `Steps` fills by its pile instead: full at the start, draining as the inputs run down.

---

Previous: [Disenchanting](disenchanting.md) · Next: [Multi-Station Programs](multi-station-programs.md)
