package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * The forges, grouped by what they are about. This list is used for the hub cards and the icon rail on every screen.
 *
 * Recipes, Items, Blocks, Mobs (drops and spawns), World (biomes, structures, ores, map), Loot Tables, Tags,
 * Enchantments, Events, History.
 */
public final class Modules {
    private Modules() {}

    public record Tile(String label, String hint, Item icon, Function<Screen, Screen> opener) {}

    private static ExtensionsClient.Tile extra(String label) {
        for (ExtensionsClient.Tile t : ExtensionsClient.tiles()) {
            if (t.label().equals(label)) {
                return t;
            }
        }
        return null;
    }

    private static void addExtra(List<Tile> out, String label) {
        ExtensionsClient.Tile t = extra(label);
        if (t != null) {
            out.add(new Tile(t.label(), t.hint(), t.icon(), t.opener()));
        }
    }

    private static List<String> mobIds() {
        List<String> ids = new ArrayList<>();
        BuiltInRegistries.ENTITY_TYPE.stream().filter(EntityType::canSummon)
                .forEach(t -> ids.add(BuiltInRegistries.ENTITY_TYPE.getKey(t).toString()));
        ids.sort(String::compareTo);
        return ids;
    }

    /** The page of one mob: what it drops and where it spawns. */
    public static Screen mobPage(Screen parent, String mobId) {
        List<Tile> tiles = new ArrayList<>();
        String lootId = "minecraft:entities/" + mobId.substring(mobId.indexOf(':') + 1);
        try {
            var type = BuiltInRegistries.ENTITY_TYPE.get(net.minecraft.resources.ResourceLocation.parse(mobId));
            lootId = type.getDefaultLootTable().location().toString();
        } catch (Exception ignored) {
            // keep the guess
        }
        final String loot = lootId;
        tiles.add(new Tile("Drops", "What this mob drops when it dies.", Items.BONE, s -> new LootTableScreen(s, loot)));
        tiles.add(new Tile("Where it spawns", "Every biome it spawns in. Change or add spawns.", Items.GRASS_BLOCK,
                s -> new MobSpawnsScreen(s, mobId)));
        tiles.add(new Tile("Stats", "Health, damage, speed, armor and notice range.", Items.IRON_SWORD,
                s -> new PropsScreen(s, "mob", mobId)));
        return new SectionScreen(parent, new StationInfo.Info("Mobs", Items.ZOMBIE_SPAWN_EGG, 0xFF3F7F3F),
                Names.display("entity", mobId), tiles);
    }

    public static List<Tile> tiles() {
        List<Tile> tiles = new ArrayList<>();

        tiles.add(new Tile("Recipes", "Crafting, furnace, smithing, anvil, grindstone and every machine recipe.",
                Items.CRAFTING_TABLE, ItemBrowserScreen::new));

        tiles.add(new Tile("Items", "Change items, make new ones, rename them, add tooltips.", Items.IRON_INGOT,
                p -> {
                    List<Tile> items = new ArrayList<>();
                    items.add(new Tile("Change an item", "Stack size, durability, fuel, rarity and food of any item.",
                            Items.ANVIL, s -> new ItemPickerScreen(s, "Pick an item to change", false, id ->
                                    Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(new PropsScreen(s, "item", id))))));
                    items.add(new Tile("Name and tooltip", "Rename any item and add lines under its name.",
                            Items.NAME_TAG, s -> new ItemPickerScreen(s, "Pick an item", false, id ->
                                    Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(new PropsScreen(s, "text", id))))));
                    items.add(new Tile("New item", "Make an item, tool or armor that does not exist yet.", Items.NETHER_STAR,
                            s -> new NewThingScreen(s, "newitem")));
                    items.add(new Tile("Hide from JEI / EMI", "Take items out of the recipe viewer list.", Items.BARRIER,
                            HiddenItemsScreen::new));
                    return new SectionScreen(p, new StationInfo.Info("Items", Items.IRON_INGOT, 0xFF3F6FB5),
                            "Changes need a game restart", items);
                }));

        tiles.add(new Tile("Blocks", "Change blocks, make new blocks and fluids.", Items.STONE,
                p -> {
                    List<Tile> blocks = new ArrayList<>();
                    blocks.add(new Tile("Change a block", "Hardness, light, slipperiness and more of any block.",
                            Items.DIAMOND_PICKAXE, s -> new ItemPickerScreen(s, "Pick a block to change", true, id ->
                                    Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(new PropsScreen(s, "block", id))))));
                    blocks.add(new Tile("Name and tooltip", "Rename any block and add lines under its name.",
                            Items.NAME_TAG, s -> new ItemPickerScreen(s, "Pick a block", true, id ->
                                    Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(new PropsScreen(s, "text", id))))));
                    blocks.add(new Tile("New block", "Make a block that does not exist yet.", Items.GOLD_BLOCK,
                            s -> new NewThingScreen(s, "newblock")));
                    blocks.add(new Tile("New fluid", "Make a fluid with its own color and bucket.", Items.WATER_BUCKET,
                            s -> new NewThingScreen(s, "newfluid")));
                    return new SectionScreen(p, new StationInfo.Info("Blocks", Items.STONE, 0xFF6B6B6B),
                            "Changes need a game restart", blocks);
                }));

        tiles.add(new Tile("Mobs", "What a mob drops and where it spawns, all in one place.", Items.ZOMBIE_SPAWN_EGG,
                p -> new IdPickerScreen(p, "Pick a mob", mobIds(), id ->
                        Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(mobPage(p, id))),
                        id -> Names.display("entity", id))));

        tiles.add(new Tile("World", "Biomes, the biome map, structures and ores.", Items.GRASS_BLOCK,
                p -> {
                    List<Tile> world = new ArrayList<>();
                    world.add(new Tile("Biomes", "Grass, leaf, water, sky and fog colors, and mobs.", Items.GRASS_BLOCK,
                            BiomeForgeScreen::new));
                    world.add(new Tile("Biome Map", "The biomes around you as a map. Click one to edit it.", Items.FILLED_MAP,
                            BiomeMapScreen::new));
                    world.add(new Tile("World Gen", "Structures (which biomes) and ores (how many, how high) in one list.",
                            Items.IRON_ORE, WorldGenScreen::new));
                    return new SectionScreen(p, new StationInfo.Info("World", Items.GRASS_BLOCK, 0xFF3F7F3F),
                            "Everything about how the world is made", world);
                }));

        tiles.add(new Tile("Loot Tables", "Blocks, chests and everything else that gives items.", Items.CHEST,
                LootBrowserScreen::new));

        addExtra(tiles, "Tags");
        addExtra(tiles, "Enchantments");

        tiles.add(new Tile("Advancements", "Make your own advancements: get an item or kill a mob.", Items.GOLDEN_APPLE,
                p -> new NewThingScreen(p, "newadv")));

        tiles.add(new Tile("Events", "When something happens, do something: messages, gifts, commands.",
                Items.REDSTONE_TORCH, EventsScreen::new));

        tiles.add(new Tile("History", "See every change with before and after pictures.",
                Items.WRITABLE_BOOK, HistoryScreen::new));
        return tiles;
    }
}
