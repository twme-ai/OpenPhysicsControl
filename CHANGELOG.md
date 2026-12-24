# Changelog

## 2.10.0 - 2026-12-24

- Added a one-step world switch: `/opc on|off|toggle [world]` runs or stops every physics rule of the player's current world or the named one. It covers the same rules as Axiom's Freeze Updates checkbox and keeps it in sync; `toggle` resumes physics when any of those rules is stopped and stops it otherwise. The reply carries a button for the opposite state.
- `/opc debug` messages are now clickable: each report is followed by buttons that allow the whole rule, only that block type, or only that entity type in the world where it happened. Only buttons that would really let the action through are shown, a report caused by an override names it with `override=`, and viewers without permission to edit that world get no buttons. Right-click reports now show the clicked block or entity as the target and the player as `by=`.
- Replies to `/opc set`, `/opc material`, and `/opc entity` carry buttons to reverse the change or clear the override.
- Added per-entity overrides: `/opc entity <rule> <entity> <on|off|toggle|clear> [world]`, stored as `entity-overrides` in world files and `default-rules.yml`. An `off` block or entity override always stops the action; otherwise an `on` override allows it.
- World names containing spaces now work in `/opc set`, `/opc material`, and `/opc entity`.
- Added Axiom support for freezing updates: with AxiomPaper installed, Axiom's World Properties window shows an OpenPhysicsControl category with a "Freeze Updates" checkbox that is a master switch over the world's physics rules. Checking it stops every freezable physics rule; unchecking closes every physics restriction and resumes all of those rules. Player interactions, natural regeneration and the opt-in block-hit cleanup stay untouched, as do material overrides. It stays in sync with rule changes (`/opc set <rule>`, `/opc set <rule> ... *`, the category menu) and `/opc reload`; OpenPhysicsControl's edit permissions are checked and refused changes are reverted. AxiomPaper is a soft dependency compiled against signature stubs that are never packaged (`verifyNoAxiom`).

## 2.9.0 - 2026-11-08

- Added `/opc set <rule> <on|off> *`, which applies one rule to every loaded world, the saved file of every unloaded world in `worlds/`, and `default-rules.yml` so new worlds follow. `toggle` is refused with `*`, and it requires OP or `openphysicscontrol.set`.
- Added `/opc debug [on|off|<rule>]` and the `openphysicscontrol.debug` permission. Each event the plugin stops is reported live to the tracing player or console with the rule, event class, world, position, target, and, where the event exposes them, its cause and remover. Repeats of the same rule and event are limited to one message per second.
- Added Mineflayer coverage for the all-worlds command and debug tracing, including 26.3 cushion detachment.

## 2.8.0 - 2026-11-01

- Updated the build to Paper `26.3.build.235-stable` and Spigot `26.3-R0.1-SNAPSHOT`, and aligned the shaded MiniMessage with Paper 26.3's Adventure 5.2.0.
- Restored `fire-damage`, `freeze-damage`, `drowning-damage`, and `fall-damage` control over blockless damage that Paper 26.3 reports as `CUSTOM`, such as `/damage … minecraft:in_fire`, by falling back to the damage type.
- Extended `hanging-entity-detachment` to 26.3 cushions, which Paper reports through `EntityBreakEvent` instead of `HangingBreakEvent`.
- Added `entity-collisions` for Paper's new entity-to-entity push event and `mob-construction` for snow golem, iron golem, copper golem, and Wither patterns.
- `vertical-plant-growth` now also holds the random-tick age of sugar cane and cactus, which previously kept counting up to 15 while growth was stopped, and classifies 26.3 cactus flowers instead of treating them as crops.
- Added `trial-vaults` to refuse trial key insertion before the key is consumed, keep inactive vaults from activating (Paper), and stop display-item cycling.
- Moved the Mineflayer suite to Paper 26.3 through a ViaVersion/ViaBackwards-bridged 26.1 client, with a test-only server-side block-use driver; 26.1.2 and 1.21.11 remain selectable targets.
- Added broad player block interaction controls with per-material overrides.
- Added player entity interaction and vehicle-entry controls.
- Added hanging entity detachment controls for item frames and paintings.
- Added block-origin explosion controls for beds and respawn anchors.
- Added a dedicated sniffer egg rule covering cracking and final hatching.
- Added independent control of initial connections on newly placed fences, panes/bars, walls, stairs, fence gates, and chests.
- Kept placement-time connections separate from neighbor `block-updates`, with per-material overrides for both sides of a placement.
- Added a GitHub Actions workflow that tests both Spigot and Paper API profiles and uploads the shaded JAR.
- Added `openphysicscontrol.set.current-world` for delegating rule changes only in a player's current world, across commands and the GUI.

## 2.7.0 - 2026-07-30

- Added exact per-world `Material` overrides while preserving every existing one-click rule value and default-rule inheritance.
- Added `/pc material <rule> <material> <on|off|toggle|clear> [world]`, configuration validation, and localized GUI override counts.
- Applied material overrides to portable block event surfaces, with dedicated partial protection for explosion block lists and whole-action cancellation for piston moves.

## 2.6.0 - 2026-07-23

- Added independent controls for standard/trial spawner output, entity explosion priming, oxygen depletion, fire/heat damage, freezing damage, and vehicle-to-entity collision.
- Kept oxygen recovery independent from oxygen depletion and kept ordinary contact damage outside the fire/heat rule.
- Added Mineflayer coverage for normal spawners, oxygen, fire/freezing, and entity explosions, plus classifier and cross-API coverage for the shared event surfaces.

## 2.5.0 - 2026-07-23

- Added independent controls for End portal frame filling and glow berry picking.
- Restored the legacy optional removal of arrows and tridents that hit blocks, preserving its disabled-by-default behavior.
- Migrated all three corresponding Dymeth PhysicsControl triggers and covered them through Mineflayer behavior tests.

## 2.4.0 - 2026-07-23

- Added automatic per-world migration from Dymeth PhysicsControl, including its pre-1.1 data layout and historical bone-meal trigger name.
- Preserved legacy source files, protected existing OpenPhysicsControl world files, and report unsupported legacy triggers clearly.
- Reorganized the GUI into the legacy-inspired three-row interaction, world, growth, and machines layout.

## 2.3.0 - 2026-07-23

- Made `tree-growth` stop the natural age 0-to-4 maturation of hanging mangrove propagules.
- Kept explicit block-state changes and `bone-meal` behavior independent from the natural maturation control.
- Added a Mineflayer black-box test for blocked and enabled hanging-propagule maturation.

## 2.2.0 - 2026-07-23

- Added `default-rules.yml` with explicit defaults for every physics rule.
- Changed per-world storage to readable world-name files with non-destructive UUID-file migration and safe filename encoding.
- Documented the tested controls and Bukkit event limitation for planted, fertilized, and hanging mangrove propagules.
- Added resource, filename-safety, and world-file migration tests.

## 2.1.0 - 2026-07-23

- Replaced the flat paginated GUI with a centered category menu and centered rule submenus.
- Made rule states explicit as physics running or physics stopped, including upgrade-safe bundled wording migration.
- Switched Paper lightning transformations to the supported `EntityZapEvent` while retaining a runtime Spigot fallback.
- Expanded Mineflayer coverage to navigate all five categories, validate layouts, and toggle the explicit state text.

## 2.0.1 - 2026-07-23

- Added `/pc` as an alias for `/openphysics`.
- Exercised the new alias through the Mineflayer localized-menu player path.

## 2.0.0 - 2026-07-22

- Expanded per-world control from 21 aggregate switches to 71 physics rules.
- Added block updates, fluid reactions, climate, redstone, portals, sculk, spawning, entity effects, and machine processing.
- Added a paginated 54-slot rule menu with localized rule groups.
- Preserved disabled 1.x aggregate settings when migrating world files.
- Added Paper/Spigot classifier tests and ten Mineflayer black-box cases for gravity, block updates, fluids, sponges, TNT, redstone, pistons, and explosion block damage.
- Added a Mineflayer player-path check for Traditional Chinese locale selection and both GUI pages.
- Registered the current Paper/Spigot knockback and cube-mob split events dynamically across their API naming differences.
- Covered hopper pickup, brewing fuel, exhaustion, breeding entry, and distinct mob-state transition events.
