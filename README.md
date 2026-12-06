# Kubed Visual (version 0.5.1)

A visual, no-code editor for modpack changes, made in game. NeoForge 1.21.1 (NeoForge 21.1.262), **needs KubeJS installed**.
Press LEFT ALT in a creative world to open the hub (change the key in Controls > Kubed Visual).

Kubed Visual is the successor of World Forge: same forges, new look, KubeJS export.

## The forges
- **Recipes**: crafting, furnace, smithing, anvil, grindstone and every machine recipe (Create, Mekanism, ...).
- **Items (new)**: *Change an item* (stack size, durability, fuel burn time, fire resistance, rarity, food; saved as
  `kubejs/startup_scripts/kubed_visual_items.js`, restart the game), *Name and tooltip* (rename any item, add tooltip lines; client script +
  `kubejs/assets/<mod>/lang/en_us.json`, press F3+T) and *New item* (your own items, tools or armor: name, kind, material, tool damage and mining speed, look, stack size, rarity, glow, fuel, food;
  `kubed_visual_new_items.js`, restart the game).
  Also *Hide from JEI / EMI*: take items out of the recipe viewer list (client script, F3+T).
- **Blocks (new)**: *Change a block* (hardness, blast resistance, light, slipperiness, walking speed, jump height, collision, tool needed),
  *Name and tooltip*, *New block* (looks like an existing block, hardness, resistance) and *New fluid* (thick or thin, any color, bucket,
  placeable). All saved as KubeJS startup scripts (restart the game).
- **Mobs (new, merged)**: pick a mob and see its **Drops** (its loot table), **Where it spawns** (every biome, with weight and
  group size; click a biome to change it, or add the mob to another biome) and **Stats** (health, attack damage, walking speed, armor,
  notice range, knockback resistance; a KubeJS script that applies to mobs spawning after a `/reload`).
- **World (merged)**: Biomes (colors, mobs, and the **Map** button), Biome Map, and **World Gen**: one list with every structure (which biomes it spawns in) and every ore or feature (how many, how high, how big), with All / Structures / Ores & features buttons, and an **Only in a biome** button that shows just what generates in one biome.
- **Loot Tables**: blocks, chests and everything else that gives items (mob drops are also under Mobs).
- **Tags** and **Enchantments**.
- **Advancements (new)**: make your own advancements (title, description, icon, frame, get an item or kill a mob, experience reward).
  Saved as data files in the Kubed Visual data pack (`/reload`).
- **Events (new)**: rules like "when a player joins, give an apple" or "when a zombie is killed, run a command".
  Also **custom commands** ("when a player types /home ..."), **a player dies**, and **a timer** ("every 60 seconds, tell everyone ..."). Saved as `kubejs/server_scripts/kubed_visual_events.js`. Events, Mob stats and Advancements have a **Reload** button (same as `/reload`).
- **History**: every change, with before and after pictures.
- **KubeJS Export** (hub, top right): writes your recipe changes to `kubejs/server_scripts/kubed_visual_recipes.js` and copies loot / tag /
  worldgen data to `kubejs/data`. Type `/reload` afterwards.
- Smooth scrolling everywhere, and long names glide sideways when you hover them.

## Settings
`config/kubedvisual/`. Settings from an older World Forge (`config/worldforge`) or Recipe Forge install are copied over the first time.
Pack Export puts a zip in `<game folder>/kubedvisual-exports/`.

## Build
GitHub Actions builds it on every push (Actions tab). Push a tag like `v0.5.1` to publish the jar on the Releases page.
Tags, Enchantments and World Gen are always built in. JEI and EMI support are left out if they cannot be built;
the line "BUILD RESULT: ..." in the build log says which one you got.

MIT licensed.
