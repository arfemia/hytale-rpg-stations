# RPG Stations

Diegetic interactive work stations for Hytale - place a block, press `F`, and watch your character
(or a stand-in performer) do the work over real time instead of an instant menu conversion.

A standalone server mod, package root `com.ziggfreed.rpgstations`. It ships one complete jar-default
station, a Sawmill, craftable at a tier 2 Workbench, with a tool-scaling yield curve, a
session-loyalty find ladder, and a rare trophy hatchet to chase, so it is playable with no content
pack at all. 1.1.0 added a second: the Disenchanting Table, in two tiers, the
stand-in for the vanilla Salvager's Workbench, where a placed piece of gear comes apart over a staged
ritual and gives back what the bench would plus Essence of Life, the occasional Essence of the Void or
Voidheart, a four-piece disenchanter's kit that forms a gear set, and a grimoire to chase; the
Greater Disenchanting Table works three pieces in a row and pays more. A Cooking Pit you BUILD
rather than craft (a ring of stone around an unlit campfire,
grilling raw food over the bare flame and cooking whole meals unattended once its iron Cooking Pot
is mounted, with dishes that burn if you forget them) is finished and held under `unreleased/` for
a later release. The engine underneath - multi-action stations, step programs, multi-station
walks, multiblock structure patterns, placed-input custody with sockets and props, unattended
work, doneness windows, the puppet performer, conditional loot, and enhancement stamping - is the
full thing, all driven from ordinary content assets a pack (or a server's own assets) can extend.

RPG Stations carries no progression vocabulary of its own and depends on no other mod. A soft
extension surface (native events plus a typed api artifact) lets another mod turn completed station
work into its own rewards, without either mod hard-depending on the other. See
[Add-ons & Integrations](docs/integrations.md).

## Install

Requires a Hytale Update 8 (0.8.x) server (it won't load on Update 7) and **Ziggfreed's CommonLib** (`>=3.0.0`), the
one hard dependency - drop its jar into your server's `Mods/` folder first, then drop the RPG
Stations jar into the same folder and restart. See
[Getting Started](docs/getting-started.md) for the full walkthrough.

In a singleplayer world that already exists, enable both jars in that world's Mods tab: Hytale leaves a
newly added mod off there. A dedicated server enables it by itself.

## Build from source

```powershell
.\build.ps1                  # build the jar, install it if a Mods folder is known
.\build.ps1 -Install:$false  # build only
```

Java 25. The Hytale server jar path is configured in `gradle.properties`. See [CLAUDE.md](CLAUDE.md)
for the developer guide.

## Documentation

- [Getting Started](docs/getting-started.md) and [Concepts](docs/concepts.md) - install and the core
  vocabulary (station, session, action, step, custody, puppet).
- [Your First Station](docs/your-first-station.md) - a worked walkthrough authoring one station end
  to end, and [Derive from Any Bench](docs/derive-from-any-bench.md) plus
  [Disenchanting](docs/disenchanting.md), the two worked examples of a station that stands in for a
  vanilla bench (the Sawmill for the Builders bench, the Disenchanting Table for the Salvage bench),
  followed by [Actions & Step Programs](docs/actions-and-steps.md),
  [Multi-Station Programs](docs/multi-station-programs.md),
  [Custody & Placed Display](docs/custody-and-placed-display.md),
  [Unattended Work](docs/unattended-work.md),
  [Structures & Sockets](docs/structures-and-sockets.md),
  [Puppet & Performers](docs/puppet-presentation.md),
  [Selection & Output Categories](docs/selection.md), [Loot & Factors](docs/loot-and-factors.md),
  [Native Composition](docs/native-composition.md),
  [Enhancement & Stamp](docs/enhancement-and-stamp.md), [Flairs](docs/flairs.md),
  [Extending Other Packs](docs/extending-other-packs.md), [Settings](docs/settings.md), and
  [Localization](docs/localization.md).
- [Commands](docs/commands.md) - the admin-gated `/rpgstations` command group.
- [Extension Channels](docs/extension-channels.md) and
  [Add-ons & Integrations](docs/integrations.md) - the typed extension surface any mod hooks to
  reward station work.
- [SCHEMA.md](SCHEMA.md) - the codec-generated field reference for every content type, regenerated
  via `gradlew generateSchemaDocs`.

See also [patch-notes/](patch-notes/) for the developer changelog.
