package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** The list of forges shown on the hub cards and in the icon rail that is on every Kubed Visual screen. */
public final class Modules {
    private Modules() {}

    public record Tile(String label, String hint, Item icon, Function<Screen, Screen> opener) {}

    public static List<Tile> tiles() {
        List<Tile> tiles = new ArrayList<>();
        tiles.add(new Tile("Recipes", "Edit crafting, furnace, smithing, anvil and grindstone recipes.",
                Items.CRAFTING_TABLE, ItemBrowserScreen::new));
        tiles.add(new Tile("Loot Tables", "Change what blocks, mobs and chests drop.", Items.CHEST, LootBrowserScreen::new));
        tiles.add(new Tile("Structures", "Choose which biomes each structure can spawn in.",
                Items.STRUCTURE_BLOCK, StructureForgeScreen::new));
        tiles.add(new Tile("Biomes", "Change grass, leaf, water, sky and fog colors, mobs, and use the biome map.",
                Items.GRASS_BLOCK, BiomeForgeScreen::new));
        for (ExtensionsClient.Tile t : ExtensionsClient.tiles()) {
            tiles.add(new Tile(t.label(), t.hint(), t.icon(), t.opener()));
        }
        tiles.add(new Tile("History", "See every change with before and after pictures.",
                Items.WRITABLE_BOOK, HistoryScreen::new));
        return tiles;
    }
}
