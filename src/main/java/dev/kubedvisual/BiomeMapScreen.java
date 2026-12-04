package dev.kubedvisual;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Biome Map: the biomes around the player drawn as a grid of squares. Hover a square to see the biome and where it is,
 * click it to pick that biome in Biome Forge. Only chunks the game has loaded are shown.
 */
public class BiomeMapScreen extends ForgeScreen {
    private static final int[] ZOOMS = {4, 8, 16, 32};    // blocks per square
    private static final int S = 12;                       // size of one square in pixels

    private int zoomIndex = 1;
    private int mapX;
    private int mapY;
    private int mapW;
    private int mapH;
    private int cols;
    private int rows;
    private int legendX;
    private int legendW;
    private ResourceLocation[] cells = new ResourceLocation[0];
    private int sampleTimer = 0;
    private final List<ResourceLocation> legendRows = new ArrayList<>();

    public BiomeMapScreen(Screen parent) {
        super(Component.literal("Biome Map"), parent);
    }

    @Override
    protected void forgeInit() {
        legendW = this.width >= 420 ? 150 : 0;
        mapX = 12;
        mapY = 36;
        mapW = this.width - 24 - (legendW > 0 ? legendW + 8 : 0);
        mapH = this.height - mapY - 34;
        cols = Math.max(1, (mapW - 8) / S);
        rows = Math.max(1, (mapH - 8) / S);
        if (cols % 2 == 0) {
            cols--;
        }
        if (rows % 2 == 0) {
            rows--;
        }
        legendX = mapX + mapW + 8;
        cells = new ResourceLocation[cols * rows];
        sample();

        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("-"), b -> zoom(1))
                .bounds(mapX, this.height - 28, 22, 20).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("+"), b -> zoom(-1))
                .bounds(mapX + 26, this.height - 28, 22, 20).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, this.height - 28, 70, 20).build());
    }

    private void zoom(int delta) {
        zoomIndex = Mth.clamp(zoomIndex + delta, 0, ZOOMS.length - 1);
        sample();
    }

    @Override
    protected void onForgeTick() {
        if (++sampleTimer >= 20) {
            sampleTimer = 0;
            sample();
        }
    }

    private int cellX(int col) {
        return mapX + (mapW - cols * S) / 2 + col * S;
    }

    private int cellY(int row) {
        return mapY + (mapH - rows * S) / 2 + row * S;
    }

    private void sample() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            return;
        }
        int step = ZOOMS[zoomIndex];
        int py = mc.player.blockPosition().getY();
        double px = mc.player.getX();
        double pz = mc.player.getZ();
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                double offX = (col - (cols - 1) / 2.0) * step;
                double offZ = (row - (rows - 1) / 2.0) * step;
                int x = Mth.floor(px + offX);
                int z = Mth.floor(pz + offZ);
                ResourceLocation id = null;
                if (level.getChunkSource().hasChunk(x >> 4, z >> 4)) {
                    id = level.getBiome(new BlockPos(x, py, z)).unwrapKey().map(ResourceKey::location).orElse(null);
                }
                cells[row * cols + col] = id;
            }
        }
    }

    private static int colorFor(ResourceLocation id) {
        String p = id.getPath();
        int h = id.hashCode() & 0x7fffffff;
        float hue;
        float sat = 0.6f;
        float val = 0.8f;
        if (p.contains("ocean") || p.contains("river")) {
            hue = 0.58f + (h % 20) / 200f;
        } else if (p.contains("desert") || p.contains("badlands") || p.contains("savanna")) {
            hue = 0.08f + (h % 30) / 300f;
        } else if (p.contains("snow") || p.contains("frozen") || p.contains("ice")) {
            hue = 0.55f;
            sat = 0.15f;
            val = 0.95f;
        } else if (p.contains("forest") || p.contains("jungle") || p.contains("taiga") || p.contains("plains")
                || p.contains("swamp") || p.contains("meadow")) {
            hue = 0.25f + (h % 40) / 400f;
        } else {
            hue = (h % 360) / 360f;
        }
        return 0xFF000000 | Mth.hsvToRgb(hue, sat, val);
    }

    private int hoverIndex(double mx, double my) {
        int col = (int) Math.floor((mx - cellX(0)) / S);
        int row = (int) Math.floor((my - cellY(0)) / S);
        if (col < 0 || row < 0 || col >= cols || row >= rows) {
            return -1;
        }
        return row * cols + col;
    }

    @Override
    protected void drawUnderWidgets(GuiGraphics g, int mx, int my) {
        Theme.panel(g, mapX - 4, mapY - 4, mapW + 8, mapH + 8);
        int hover = hoverIndex(mx, my);
        Map<ResourceLocation, Integer> counts = new HashMap<>();
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int index = row * cols + col;
                ResourceLocation id = cells[index];
                int cx = cellX(col);
                int cy = cellY(row);
                if (id == null) {
                    g.fill(cx + 1, cy + 1, cx + S - 1, cy + S - 1, 0xFF1A1D24);
                    continue;
                }
                counts.merge(id, 1, Integer::sum);
                int color = colorFor(id);
                if (index == hover) {
                    color = Theme.mix(color, 0xFFFFFFFF, 0.4f);
                }
                g.fill(cx + 1, cy + 1, cx + S - 1, cy + S - 1, color);
            }
        }
        // you are here
        int midCol = (cols - 1) / 2;
        int midRow = (rows - 1) / 2;
        Ui.outline(g, cellX(midCol), cellY(midRow), S, S, 0xFFFFFFFF);

        // legend
        if (legendW > 0) {
            Theme.panel(g, legendX, mapY - 4, legendW, mapH + 8);
            g.drawString(this.font, "Biomes in view", legendX + 8, mapY + 4, Theme.TEXT, false);
            g.drawString(this.font, "1 square = " + ZOOMS[zoomIndex] + " blocks", legendX + 8, mapY + 16, Theme.MUTED, false);
            List<Map.Entry<ResourceLocation, Integer>> sorted = new ArrayList<>(counts.entrySet());
            sorted.sort((a, b) -> b.getValue() - a.getValue());
            legendRows.clear();
            int y = mapY + 34;
            for (Map.Entry<ResourceLocation, Integer> e : sorted) {
                if (y > mapY + mapH - 10) {
                    break;
                }
                legendRows.add(e.getKey());
                boolean rowHot = Ui.inside(mx, my, legendX + 4, y - 2, legendW - 8, 12);
                if (rowHot) {
                    Theme.round(g, legendX + 4, y - 2, legendW - 8, 12, 3, Theme.CARD_HOVER);
                }
                g.fill(legendX + 8, y, legendX + 16, y + 8, colorFor(e.getKey()));
                Ui.scrollText(g, this.font, Names.pretty(e.getKey().toString()), legendX + 22, y, legendW - 50,
                        Theme.TEXT, rowHot);
                String n = String.valueOf(e.getValue());
                g.drawString(this.font, n, legendX + legendW - 8 - this.font.width(n), y, Theme.MUTED, false);
                y += 12;
            }
        }
        g.drawString(this.font, "Biome Map", 12, 12, Theme.TEXT, false);
        g.drawString(this.font, "Click a square or a name on the right to open that biome. White outline = you.", 12, 24, Theme.MUTED, false);
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        int hover = hoverIndex(mouseX, mouseY);
        if (hover >= 0 && cells[hover] != null) {
            ResourceLocation id = cells[hover];
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(Names.pretty(id.toString())));
            lines.add(Component.literal(id.toString()));
            g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
        }
        drawStatus(g, 60, this.height - 28, this.width - 150);
    }

    @Override
    public boolean forgeMouseClicked(double mx, double my, int button) {
        if (super.forgeMouseClicked(mx, my, button)) {
            return true;
        }
        if (button == 0) {
            int hover = hoverIndex(mx, my);
            if (hover >= 0 && cells[hover] != null) {
                openBiome(cells[hover]);
                return true;
            }
            if (legendW > 0) {
                for (int i = 0; i < legendRows.size(); i++) {
                    if (Ui.inside(mx, my, legendX + 4, mapY + 34 + i * 12 - 2, legendW - 8, 12)) {
                        openBiome(legendRows.get(i));
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Goes to Biome Forge with this biome already selected. */
    private void openBiome(ResourceLocation id) {
        Screen target = this.parent instanceof BiomeForgeScreen bf ? bf.parent : this.parent;
        this.minecraft.setScreen(new BiomeForgeScreen(target, id));
    }

    @Override
    protected void scrollPage(int delta) {
        zoom(delta);
    }
}
