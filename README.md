# Kubed Visual (version 0.1.1)

A visual, no-code editor for modpack changes, made in game. NeoForge 1.21.1 (NeoForge 21.1.262), **needs KubeJS installed**.
Press LEFT ALT in a creative world to open the hub (change the key in Controls > Kubed Visual).

Kubed Visual is the successor of World Forge: same forges, new look, KubeJS export.

## Forges
- Recipe Forge, Loot Forge, Structure Forge, Biome Forge, Tag Forge, Enchantment Forge, World Gen Forge, History
  (all as in World Forge; see below for what is new).
- **Biome Map (new)**: the biomes around you as a hex map. Hover for the name, click a hex to open that biome in Biome Forge.
  Mouse wheel or the + / - buttons change how many blocks one hex covers. Only chunks the game has loaded are shown.
- **KubeJS Export (new, hub, top right)**: writes your recipe changes to `kubejs/server_scripts/kubed_visual_recipes.js`
  (`event.custom` for changed recipes, `event.remove` for disabled ones) and copies loot / tag / worldgen data files to `kubejs/data`.
  Type `/reload` afterwards. Station Forge combinations, biome colours and mob spawns are stored in `config/kubedvisual`
  and are included in Pack Export, not in the KubeJS export.
- New dark theme: icon rail, cards, flat rounded buttons.

## Settings
`config/kubedvisual/`. Settings from an older World Forge (`config/worldforge`) or Recipe Forge install are copied over the first time.
Pack Export puts a zip in `<game folder>/kubedvisual-exports/`.

## Build
GitHub Actions builds it on every push (Actions tab). Push a tag like `v0.1.1` to publish the jar on the Releases page.
The build tries to include everything (extra forges + JEI + EMI) and falls back to less if a part cannot be built;
the line "BUILD RESULT: ..." in the build log says which one you got.

MIT licensed.
