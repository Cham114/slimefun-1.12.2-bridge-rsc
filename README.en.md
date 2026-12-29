[简体中文](README.md) | [English](README.en.md)

# RykenSlimefunCustomizer 27.3 Compatibility Port

This repository is a static-configuration compatibility port of RykenSlimefunCustomizer (RSC) 27.3 for Paper/Spigot 1.12.2 and the Slimefun 1.12.2 Bridge core, compiled and run on Java 8. It reads RSC YAML data packs and registers the subset of items, recipes, machines, generators, capacitors, and researches that it supports. This is not a full reimplementation of the original plugin: the addon ships no built-in items, and all content comes from configuration packs in the data directory. See [PORT.md](PORT.md) for the verified scope, expected acceptance steps, and known gaps.

## What Works

**Pack loading**

- Reads UTF-8 `info.yml` files under `addons/<pack>/`, supporting `id`, `depends` (topological ordering), `pluginDepends` (presence check), and `enabled`. Packs are ordered by directory name; the first definition wins for duplicate packs or items. Missing or circular dependencies produce warnings.
- `strict-plugin-depends: true` is the default. You may create `config.yml` manually in the data directory and set it to `false` to downgrade a missing Bukkit plugin to a warning; this does not supply that plugin's items or behavior. `debug: true` prints all diagnostics; otherwise only the first 40 warnings are printed.
- An empty data directory generates no sample packs or configuration directory and registers no items. Only admin-reviewed, trusted YAML files are read.

**Items and groups**

- `groups.yml` supports `item` and `tier`; `nested` / `sub` groups are flattened, and the guide category is created when the first item is registered. An invalid group icon falls back to a book; an unknown item material does not fall back.
- `items.yml` supports `item_group`, `item`, `name` / `lore` / `glow`, `enchants` (old key-name mapping), `amount`, `hidden`, `placeable`, and `lateInit`. Original item IDs are preserved.
- Supports `&` color codes with RGB stripped; some 1.13+ materials are mapped to 1.12 names and data values. `skull_hash` / `skull_base64` / `skull_url` degrade to a plain player head without network access, and textured-head recipes are not downgraded to arbitrary heads.

**Recipes and researches**

- Supports sparse, 1-based `recipe.1` … `recipe.9`. Ingredients may be vanilla `mc` or registered `slimefun` references, with retries for forward references. `amount` takes precedence over `item.amount` for recipe output, and the base item amount is 1.
- Recipe types are registered according to what the core actually provides. `recipe_types.yml` only supplies custom guide icons and does not create machine processes. Recipes with type `NULL`, no type, or no ingredients are not registered as empty machine recipes; invalid materials, invalid types, and circular references are not patched up by deleting slots.
- `researches.yml` supports `id` / `name` / `levelCost` / `items` and only binds this addon's items that are not already linked to a research.

**Machines, generators, and capacitors**

- `recipe_machines.yml` and static `recipes` in `machines.yml` support unordered multi-input and multi-output, per-slot amounts, repeated requirements, `noConsume`, `forDisplay` (skipped during execution), `chance`, and `chooseOne`.
- Machines run for `max(1, ceil(2 × seconds / speed))` core ticks. `energyPerCraft` is interpreted as energy consumed per working tick; a configuration whose energy capacity is too small is rejected.
- `mat_generators.yml` supports `tickRate` / `outputItem` / `status` / `per`; `capacitors.yml` supports `capacity`. Grid integration uses the core's `ChargableBlock` / `EnergyNet`.
- Output space is reserved for the maximum possible output, and ingredients are consumed only when work completes. Machines without an executable process do not produce and emit a warning.

**Menus and interaction**

- `menus.yml` is read by machine ID for `title` / `slots` / `progressbar`. `input` / `output` are 0-based slot arrays; the defaults are 10, 11 for input and 15, 16 for output.
- Reuses the core's menus, storage, right-click handling, synchronized tickers, cargo slots, and player-break drops. Insertion, dragging, and inventory shift-transfer into non-input top slots are blocked; feed items with normal clicks.

## Requirements

- Paper or Spigot 1.12.2.
- Java 8.
- A Slimefun 1.12.2 Bridge core from the same release family as this addon (the compiled core provides the required CSCoreLib-compatible classes).
- No separate CS-CoreLib installation.
- No original RSC plugin at runtime.

## Installation

1. Put the core jar and this addon's `RykenSlimefunCustomizer-Bridge.1.jar` in the server's `plugins/` directory.
2. Restart the server. The addon only reads YAML under `plugins/RykenSlimefunCustomizer/addons/<pack>/`; it never downloads or generates pack data. With an empty data directory, no items are registered.
3. A full server restart is required after configuration changes. Hot reload is not supported.
4. Validate on a dedicated test server and take a backup first. The core saves item, research, and block data according to its own logic; this addon never cleans that data up.

To test, copy the repository's entire `test-packs/RSCBridgeTest/` directory to `plugins/RykenSlimefunCustomizer/addons/RSCBridgeTest/`, keeping `info.yml` at that level.

## Building from Source

The build machine needs JDK 8 and Python 3.

```bash
git clone https://github.com/Cham114/slimefun-1.12.2-bridge.git slimefun-work
git clone <this-repository-url> slimefun-work/addons/RykenSlimefunCustomizer
cd slimefun-work/core
python build.py --addons --test
```

The output is `core/dist/RykenSlimefunCustomizer-Bridge.1.jar`, with the core jar alongside it. `build.py` compiles every addon present under `addons/`; if only this addon is present, it builds the core plus this addon. The jar contains only the compiled `src/main/java` output and `src/main/resources`; `test-packs/` is not included.

## Test Pack and Commands

- `/rsc list` lists the data packs that entered the scan.
- `/rsc info` prints the loading summary; `/rsc` with no arguments prints the same summary. Both commands require permission `rsc.admin` (default: OP).
- After installing `test-packs/RSCBridgeTest/` as `addons/RSCBridgeTest` and restarting, PORT.md records the expected output `RSCBridgeTest` and `packs=1 groups=1 items=5 machines=2 processes=3 researches=0 warnings=0`. `items` includes machines and capacitors. These are expected acceptance values from PORT.md, not measured results of a live run; an empty data root reports all zeros.
- Machine tests require the core setting `URID.enable-tickers`. Detailed acceptance steps for the pack (enhanced crafting table, press, generator, and capacitor) are in [PORT.md](PORT.md).

## Repository Structure

```text
PORT.md                    Port scope, verification notes, and known gaps
src/main/java/port/rsc/    Java sources
src/main/resources/        plugin.yml, config.yml
test-packs/RSCBridgeTest/  Optional test data pack (not included in the jar)
README.md / README.en.md   Chinese / English documentation
```

## Scope and Limitations

This addon is a configuration-driven compatibility layer, not a complete replacement for RSC. Unsupported or unimplemented features include scripts and commands, downloading dependencies / samples / updates, the original editor, packaging and hot reload, nested parent pages and buttons, standalone menus, `saveditem` or external platforms, models / textures / components / NBT, full enchantment attributes, script items, food and armor effects, drops, GEO / world generation, generators / solar power, and other readers such as templates / linking / multiblocks / workbenches. Script-driven machines are skipped outright. Extra fields do not necessarily produce warnings, so this addon must not be advertised as supporting a whole modpack as-is.

Other limitations:

- Configuration is parsed only during startup. External addons must already have registered their items; later-enabled plugins are not waited for. `pluginDepends` only checks whether a plugin exists, not whether it enabled successfully.
- Material name coverage is incomplete. Modern-only materials or unported addons can cause related entries to be skipped. Custom heads with the same appearance do not keep their textures; `glow` is simulated with a hidden durability enchantment.
- Final matching of `recipe_type`, amount support, and machine behavior depend on the core; not every type is guaranteed to be craftable.
- Machine progress is held in memory and resets on restart; consumed energy is not refunded. Inputs and outputs use the core's storage. Chances roll independently by percentage; `chooseOne` uses cumulative weights, leaving a gap below 100 and normalizing above 100.
- Progress is shown as a percentage with colored glass. `progressBarItem`, dynamic scripts, dedicated non-consumed slots, showing all machine processes, explosions / robot removal, and similar behaviors are not replicated. Tick and probability semantics are inferred from configuration and have not been compared item by item with the original JAR.
- Startup time and memory for large packs, async cargo / energy-grid concurrency on older cores, chunk unloading, and restart persistence still need stress testing on a real server.

See [PORT.md](PORT.md) for the authoritative list of differences.

## Related Repositories

- Core repository: [Cham114/slimefun-1.12.2-bridge](https://github.com/Cham114/slimefun-1.12.2-bridge)
