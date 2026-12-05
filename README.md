# Kubed Visual (version 0.2.0)

A visual, no-code editor for modpack changes, made in game. NeoForge 1.21.1 (NeoForge 21.1.262), **needs KubeJS installed**.
Press LEFT ALT in a creative world to open the hub (change the key in Controls > Kubed Visual).

Kubed Visual is the successor of World Forge: same forges, new look, KubeJS export.

## The forges
- **Recipes**: crafting, furnace, smithing, anvil, grindstone and every machine recipe (Create, Mekanism, ...).
- **Items (new)**: pick any item and change stack size, durability, fuel burn time, fire resistance, rarity and food.
  Saved as `kubejs/startup_scripts/kubed_visual_items.js` (restart the game).
- **Blocks (new)**: hardness, blast resistance, light, slipperiness, walking speed, jump height, collision, tool needed.
  Saved as `kubejs/startup_scripts/kubed_visual_blocks.js` (restart the game).
- **Mobs (new, merged)**: pick a mob and see its **Drops** (its loot table) and **Where it spawns** (every biome, with weight and
  group size; click a biome to change it, or add the mob to another biome).
- **World (merged)**: Biomes (colors, mobs, and the **Map** button), Biome Map, Structures (which biomes they spawn in) and World Gen (ores).
- **Loot Tables**: blocks, chests and everything else that gives items (mob drops are also under Mobs).
- **Tags** and **Enchantments**.
- **Events (new)**: rules like "when a player joins, give an apple" or "when a zombie is killed, run a command".
  Saved as `kubejs/server_scripts/kubed_visual_events.js` (type `/reload`).
- **History**: every change, with before and after pictures.
- **KubeJS Export** (hub, top right): writes your recipe changes to `kubejs/server_scripts/kubed_visual_recipes.js` and copies loot / tag /
  worldgen data to `kubejs/data`. Type `/reload` afterwards.
- Smooth scrolling everywhere, and long names glide sideways when you hover them.

## Settings
`config/kubedvisual/`. Settings from an older World Forge (`config/worldforge`) or Recipe Forge install are copied over the first time.
Pack Export puts a zip in `<game folder>/kubedvisual-exports/`.

## Build
GitHub Actions builds it on every push (Actions tab). Push a tag like `v0.2.0` to publish the jar on the Releases page.
Tags, Enchantments and World Gen are always built in. JEI and EMI support are left out if they cannot be built;
the line "BUILD RESULT: ..." in the build log says which one you got.

MIT licensed.
