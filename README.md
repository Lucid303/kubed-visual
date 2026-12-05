# Kubed Visual (version 0.1.8)

A visual, no-code editor for modpack changes, made in game. NeoForge 1.21.1 (NeoForge 21.1.262), **needs KubeJS installed**.
Press LEFT ALT in a creative world to open the hub (change the key in Controls > Kubed Visual).

Kubed Visual is the successor of World Forge: same forges, new look, KubeJS export.

## Forges
- Recipes, Loot Tables, Structures, Biomes, Tags, Enchantments, World Gen, History
  (all as in World Forge; see below for what is new).
- **Biome Map (new)**: in Biomes, press **Map** (below Mobs). The biomes around you are drawn as a grid of squares;
  hover for the name, click a square (or a name in the list on the right) to open that biome in Biomes. Mouse wheel or + / - change how many blocks one square
  covers. Only chunks the game has loaded are shown.
- **KubeJS Export (new, hub, top right)**: writes your recipe changes to `kubejs/server_scripts/kubed_visual_recipes.js`
  (`event.custom` for changed recipes, `event.remove` for disabled ones) and copies loot / tag / worldgen data files to `kubejs/data`.
  Type `/reload` afterwards. Station Forge combinations, biome colours and mob spawns are stored in `config/kubedvisual`
  and are included in Pack Export, not in the KubeJS export.
- Smooth scrolling everywhere (mouse wheel glides row by row, drag the scroll bar on the right of a list); long names glide sideways when you hover them.
- New dark theme: flat rounded buttons and text boxes, cards, and an icon rail on the left of **every** screen (click an icon to jump to that forge, click the K for the hub).

## Settings
`config/kubedvisual/`. Settings from an older World Forge (`config/worldforge`) or Recipe Forge install are copied over the first time.
Pack Export puts a zip in `<game folder>/kubedvisual-exports/`.

## Build
GitHub Actions builds it on every push (Actions tab). Push a tag like `v0.1.8` to publish the jar on the Releases page.
Tags, Enchantments and World Gen are always built in. JEI and EMI support are left out if they cannot be built;
the line "BUILD RESULT: ..." in the build log says which one you got.

MIT licensed.
