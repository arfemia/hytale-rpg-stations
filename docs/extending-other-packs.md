# Extending Other Packs

ExtensionAsset: add to another pack's content additively, without owning or replacing its files.

A fourth-party pack often wants to ADD something to a station or action a different, third-party pack
ships - a contribution on a new channel, an extra loot table, a bonus ritual step - without owning that
station's file (which would mean re-shipping the whole thing and risking drift) or replacing it
wholesale (which would silently discard whatever the original author changes later). **ExtensionAsset**
is the one mechanism for exactly this: additive-only composition onto content you did not author.

## The shape

An extension lives at `Server/RpgStations/Extensions/<Name>.json` (Pattern A, id = lowercased
filename). It names EXACTLY ONE target, and carries only the payload groups that target type accepts:

```json
{
  "Target": { "Station": "Sawmill", "Action": "Mill" },
  "Priority": 0,
  "Bonus": { "Lootables": ["SawmillLuckTiers"] }
}
```

`Target` names ONE target through orthogonal leaves, never a discriminator-plus-id pair. Since a
station's own groups live entirely on its actions, only `Actions` (new entries) targets a station
directly - every mechanical payload key targets an ACTION instead:

| Target | Payload keys it may carry |
|---|---|
| `{Station: "<id>"}` | `Actions` (NEW entries added to the station's ordered list; the base wins an Id collision, and an added action is selected only after every base action unless `ActionsAnchor` places it), `ActionsAnchor` (where those actions join the list: exactly one of `{After: "<actionId>"}`, `{Before: "<actionId>"}`, `{AtStart: true}`, `{AtEnd: true}`) |
| `{Action: "<id>"}` | `PerCycleContributions`, `Bonus`, `ContributionScale`, `Pace`, `Conversions`, `Steps`, `Anchors` (new keys only), `Puppet`, `Custody`, and the per-worker overlays `Recipe`, `Tool`, `Work` and `StepOverlays`, and the station `Page` |
| `{Station: "<id>", Action: "<id>"}` | the same Action payload keys, applied only where THAT station resolves that action id |
| `{Lootable: "<id>"}` | `Rolls` (appended) |
| `{RollPool: "<id>"}` | `Entries` (appended) |

A `{Lootable}` extension's `Rolls` join the table itself, not just a station's view of it: they run
after the table's own rolls and after every file that adds to it through `ContributesTo`, at every
site that rolls the table, a chest, a quest reward or another mod's drop as much as a station. So
author them for wherever the table is rolled: a station-only reward kind (`rpgstations:output_items`,
`rpgstations:contribution`, `rpgstations:effect`) in an appended roll pays nothing at a site that is
not a station. It counts as lost there, and it is logged where that site reports lost rewards.

A `{RollPool}` extension's `Entries` join the pool the same way: they come after the pool's own
entries for every stamp that draws from it, a station's `Stamp` step or a stamped item handed out as
a reward anywhere else, and the pool keeps the name and rarity it gives what it stamps.

Authoring a payload key the target type does not accept is a content-audit finding, never a silent
no-op left undocumented.

An `Action` target names the id the engine resolves that action by: the `ActionAsset` id when a
station's entry `Ref`s one (so the extension reaches EVERY station that shares that action), else
the station's own inline `Id` for that entry.

### Bare or station-scoped?

An action id is not globally unique, so the two Action shapes answer two different questions:

- **`{Action: "PrepFish"}`** - "wherever this action runs". The reach IS the point when the target is
  a shared `ActionAsset` several stations `Ref`: one extension, every station that reuses the ritual.
- **`{Station: "Sawmill", Action: "Mill"}`** - "this station's copy of it". Use this when the action
  is a station's own inline entry, or when a shared action should be tuned on ONE station only. It is
  also the safe shape against id collisions: another pack shipping its own `Mill` action never picks
  up your payload.

Scoping changes nothing else - the same payload keys, the same merge rules, the same apply order.
The content audit resolves a scoped target as "that station exists AND resolves that action id", and
it reports a collision only between claims that genuinely meet: two extensions claiming the same key
on the same action id but on DIFFERENT stations are correctly silent, while a bare claim and a scoped
one on that key - both of which apply on the scoped station - are reported.

## Merge and conflict rules

1. **Additive only.** An extension never mutates, replaces, or removes anything the base already
   authored - replacing a whole file stays a load-order concern, not this mechanism's job.
2. **Keyed collections** - a Station target's `Actions` (an ORDERED array, but still keyed by `Id`) and
   an Action target's `Anchors` (a map) both let the BASE win an Id/key collision; a new key is folded
   in (an added action joins at the END, so it is selected only AFTER every base action, since
   selection order follows authored order, unless the extension's `ActionsAnchor` names another
   place), and among several extensions adding new keys, apply order (below) decides.

   **A gated variant.** Selection is gate-aware: the engine takes the first action, in order, whose
   `Select` matches AND whose own `Requires` lets the player in, and yields to the next matching one
   otherwise. So an action placed `{Before: "Mill"}` with a `Requires` of its own is a VARIANT of
   `Mill`: it runs for the players its gate admits (a talent, a quest, a permission) and every other
   player still gets `Mill`. Placed ahead with no `Requires` and no narrower `Select`, it would run for
   everybody and `Mill` would never be reached, which the content audit reports
   (`EXTENSION_ACTION_SHADOWS`). A variant is its own action: the Action-targeted extensions that
   reach `Mill` (its contributions, its extra tables) do not reach it, so give it its own (a `Parent` child of
   the base action's extension that changes only `Target` is the short way), and a standalone
   `ActionAsset` with `Parent` set to the base action authors only what the variant changes. One
   variant runs a session, so two variants of one action do not combine, and a pile loaded under a
   variant belongs to it. A variant is the shape for a genuinely different job; to let a worker's own
   settings change how the SAME job runs (two at a time, slower and luckier, a beat left out, a
   different fallback route), author the per-worker overlays below on the base action instead: they
   all stay one action, so they combine and every pile stays everyone's.

```json
{
  "Target": { "Station": "Sawmill" },
  "ActionsAnchor": { "Before": "Mill" },
  "Actions": [ { "Id": "Rip_Cut", "Ref": "Yourmod_Mill_Rip_Cut",
                 "Requires": { "Factors": [ { "Factor": "yourmod:technique", "Param": "Rip_Cut", "Min": 1 } ] } } ]
}
```
3. **Unkeyed arrays** (`PerCycleContributions`, `Conversions`, `Rolls`, `Entries`) - pure append, in
   apply order.
4. **Nested per-leaf overlay** (`Puppet`, `Custody`, `ContributionScale`, and the per-worker
   overlays `Recipe`, `Tool`, `Work`, `StepOverlays` described below) - recursively, at every
   nesting depth, an AUTHORED extension leaf wins and an unauthored one leaves the base's own value
   intact; among several extensions the later (higher-priority) one overlays on top.

   **OVERLAY IS NOT EXTENSION.** An overlay RE-TUNES leaves of something the base already authored;
   it never grows the base's closed vocabulary. `Custody.Sockets` is the one keyed collection inside
   an overlayable group, and it composes with both faces at once: an overlay entry whose socket id
   the base already authors deep-merges per leaf (the re-tuning face - retint one socket's `Display`
   without touching its `Match` or capacity), while an id the base does not author is APPENDED as a
   new socket (the additive face; the base's authored order, which is placement priority, is never
   disturbed). Within one merged socket the base keeps every leaf the overlay does not explicitly
   author - the base wins everything unsaid. A socket's `Item`/`Block` route pair is the one
   leaf-walk exception: an overlay authoring a route group commits the socket to THAT route (its
   group merges per leaf, the base's other route drops), and an overlay authoring neither keeps the
   base's untouched. `Custody.States` stays the contrast case: it has no collection, so an overlay
   may re-skin its state names per leaf and can never add a state the engine does not know.
5. **Ordered step insertion** (`Steps`) - each insertion carries an `Anchor`, exactly one of
   `{After: "<stepId>"} | {Before: "<stepId>"} | {AtStart: true} | {AtEnd: true}`. A missing or
   dangling `After`/`Before` target degrades to `AtEnd` plus a content-audit note. Inserted steps
   need their own `Id`s so a LATER extension can anchor on one of THEM. Which program an insertion
   reaches is decided entirely by the extension's `Target` - the two Action shapes above are the one
   aiming mechanism, so an insertion names no action of its own and an extension whose insertions
   belong to two different actions is two extensions.

   An insertion ADDS beats to a program the target action **already authors**. An action with no
   `Steps` of its own runs the recipe-driven convert loop instead, and no insertion can turn it into
   a step-programmed one - that would silently bypass its conversion check. To extend that shape,
   append `Conversions` or a `Bonus` roll.

```json
{
  "Target": { "Action": "PrepFish" },
  "PerCycleContributions": [ { "Channel": "yourmod:craft_quality", "Param": "COOKING", "Amount": 8.0 } ]
}
```

This is the shape a fish-exemplar pack-side extension uses: it is the ONLY thing that makes the jar's
`PrepFish` action post anything at all - the jar action declares no contributions, and this one small
file is entirely responsible for wiring the two together.

### Per-worker overlays

Four overlays let a pack tune how another pack's action works for each worker, through the
[per-worker settings](actions-and-steps.md#per-worker-settings-on-one-action) the action's own groups
carry. Each merges per leaf (rule 4), and each reaches only the leaves listed here; anything else it
authors does nothing, and the content audit says so (`EXTENSION_OVERLAY_IGNORED`):

| Overlay | Leaves it reaches | What stays the action's |
|---|---|---|
| `Recipe` | `Batch`, every `Yield` leaf (its `Ladder` included), and the leaves of the fallback routes the action already authors (`CraftingShare.Share`/`PreferWhen`/`Ladder`, `EssenceOnly.Enabled`/`PreferWhen`) | the rows (append them through `Conversions`), `FromCrafting`, `Doneness`, the fallback's gear filter `Input`, and any route the action does not author: an overlay tunes how a piece falls back, never widens which pieces do. An action with no `Recipe` gets none. |
| `Tool` | `Durability` (`PerSwing`, `PerCycle`, `MinStartPercent`, `Ladder`) | which tool the action takes (`Tags`, `Gather`, `Ids`); an action with no `Tool` wears nothing |
| `Work` | `Unattended`, every leaf (it can give an action unattended work it never authored) | the loop's cadence and bounds (scale the loop with `Pace` instead) and its `PerCycleContributions` (append those through the top-level payload) |
| `StepOverlays` | a map keyed by a beat's `Id` in the program the action runs (its own beats and every inserted one): `SkipWhen` | the beat's phases, timing and presentation |

```json
{
  "Target": { "Station": "Sawmill", "Action": "Mill" },
  "Recipe": { "Batch": { "Min": 1, "Max": 2,
              "Factors": [ { "Factor": "yourmod:technique", "Param": "Double_Cut", "Weight": 1 } ] } },
  "Tool": { "Durability": { "Ladder": {
            "Factors": [ { "Factor": "yourmod:technique", "Param": "Double_Cut" } ],
            "Floors": [ { "Min": 1, "Scale": 2 } ] } } },
  "Work": { "Unattended": { "Requires": { "Factors": [ { "Factor": "yourmod:technique", "Param": "Lumber_Camp", "Min": 1 } ] } } },
  "Pace": { "Ladder": { "Factors": [ { "Factor": "yourmod:technique", "Param": "Fine_Cut" } ],
                        "Floors": [ { "Min": 1, "Scale": 1.5 } ] } }
}
```

```json
{
  "Target": { "Station": "Disenchanting_Table", "Action": "Disenchant" },
  "StepOverlays": { "Draw": { "SkipWhen": { "Factors": [ { "Factor": "yourmod:technique", "Param": "Quick", "Min": 1 } ] } } }
}
```

Author each setting opt-in: the gate passes, or the ladder reaches a floor, only for the worker it
names. Everyone else, and a server where the factor is unknown, runs the action exactly as its own
author wrote it.

### The station page

A station has a page a worker opens by crouching and pressing the station with an empty hand. It is empty until an
extension adds sections to it (`Page.Sections`, on an Action target), and a worker who holds none of them gets the
press as before. Each section is a heading (`TitleKey`, a key of `rpgstations.lang` in your own pack) and one or both of
two groups, and is shown only to a worker its own `Requires` lets in, so a technique, a rank or a permission opens it
with no code:

| Group | What it shows |
|---|---|
| `Odds` | What the next cycle can pay THIS worker for the piece the next pass works (the queue's next filled socket under `Work.Queue`, else the first; with none, the page says to put one there). One line per item (`Items`, or every item the tables could pay): its least and most, and the chance it pays any at all. The tables are the ones the cycle rolls through the program's own rules (the beats the worker leaves out, the Bonus and each beat's `Roll`, the tables extensions add), and the numbers come from the same gates, chances, ladders and pool weights a roll reads. The worker is read as they would stand working at the station (a stat reads as `ziggfreedcommon:station_stat_now` for the station and the piece, so a share bound to working there counts when its session and piece knobs hold on the first cycle), with an empty hand: what they hold while working counts on top, and the page says so. A native drop list cannot be read ahead and shows nothing. Edge cases the log does not cover: a table that pays one item from both an `Expected` and a non-`Expected` roll inside one nested `Lootable` reward counts all of that item landed there as a find, and a `Lootable` reward inside an `Expected` roll logs its finds without odds. `NextFloor` adds the reading one factor must reach for the next step of a ladder in those tables that pays one of the section's `Items` (its `LabelKey` takes the number needed as `{0}` and the worker's own as `{1}`), under its own `Requires`. |
| `Log` | The worker's last finds under the section's `Id`, newest first, each with the odds its pass held for it. `Show` is a formula (Base plus weighted Factors) for how many to list, never more than `Page.LogKeep` in the [settings](settings.md). Finds are written where the station pays them (an item a roll not marked `Expected` paid, plus what a `Lootable` reward inside such a roll landed from a table that pays it as a find) and kept with the player, so they survive a relog. Two stations that name the same section `Id` share one log. |

```json
{
  "Target": { "Station": "Disenchanting_Table", "Action": "Disenchant" },
  "Page": { "Sections": [
    { "Id": "Essence_Odds", "TitleKey": "page.essence.title",
      "Requires": { "Factors": [ { "Factor": "yourmod:technique", "Param": "Read_Table", "Min": 1 } ] },
      "Odds": { "Items": [ "Ingredient_Life_Essence" ] } },
    { "Id": "Finds", "TitleKey": "page.finds.title",
      "Requires": { "Factors": [ { "Factor": "yourmod:technique", "Param": "Keep_Log", "Min": 1 } ] },
      "Log": { "Show": { "Base": 10 } } }
  ] }
}
```

### Apply order

When several extensions could touch the same target, they apply in one deterministic order: `Priority`
ascending (a HIGHER priority applies LATER, and wins a key-collision or same-leaf tie), then extension
id alphabetically. This is a total order over distinct assets (ids are unique), so a stable sort fully
determines the result on every server regardless of pack load order - two extensions anchored on the
SAME step insertion point apply in exactly this order too.

### Composition order with native Parent

Extensions apply to the `Parent`-resolved target AT READ TIME, and extension additions do **not** flow
down `Parent` chains themselves: a bare `{Target: {Action}}` extension reaches every station that
references that action via `Ref` (a station-scoped one stops at the station it names); a
`{Target: {Station}}` `Actions` append applies to that ONE station only, even if another station
inherits from it via `Parent`.

## Avoiding double-counted contributions

`PerCycleContributions` APPENDS, it never replaces. If the base already posts
`{Channel: "yourmod:craft_quality", Param: "OAK", Amount: 8.0}` and an extension adds an entry for the
SAME `(Channel, Param)` pair, the amounts SUM - the effective total doubles to 16.0 per cycle rather
than crediting something new. An extension should add a genuinely NEW pair; to retune an existing one
on content you do not own, that is a request to the base author, not something this mechanism can
safely do for you.

The content audit catches this for you: `EXTENSION_CONTRIBUTION_DUPLICATE` fires when an extension
appends a `(Channel, Param)` pair the base - or another extension on the same target - already
declares, and names the colliding extensions.

## Deliberately non-extensible

A few things are intentionally left OUT of this mechanism, because additive composition would be the
wrong tool for them:

- `Requires` - an extension must never tighten or loosen another author's access gate.
- `Settings` - the server-wide singleton is an owner-only concern.
- `Custody.States` - the visual empty/loaded/working trio itself; there is nothing meaningful to
  append to it (the surrounding `Custody` group's OTHER leaves, like `Display`, are still overlayable
  per the per-leaf rule above).
- Scalar groups (`Worker.Hold`, `Worker.Camera`, `Worker.Animation`, every `Work` leaf but
  `Unattended`, `Recipe.FromCrafting`, `Recipe.Doneness`, and which tool an action takes) -
  overriding these is load-order's job (a full replacement or a `Parent` override), not an additive
  extension. `Recipe.Conversions` is appended per rule 3 above, and the per-worker leaves of
  `Recipe`, `Tool` and `Work` overlay per the section above.
- The internals of an existing `Roll` - an extender adds their OWN new Roll beside it instead of
  reaching inside someone else's.
- `FlairAsset.Moments` - see [Flairs](flairs.md); the flair union already composes without needing this
  mechanism.

---

Previous: [Flairs](flairs.md) · Next: [Settings](settings.md)
