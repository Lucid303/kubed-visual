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
 * Biome Map: the biomes around the player drawn as a hex grid. Hover a hex to see the biome and where it is,
 * click it to open that biome in Biome Forge. Only chunks the game has loaded are shown.
 */
public class BiomeMapScreen extends ForgeScreen {
    private static final int[] ZOOMS = {8, 16, 32, 64};   // blocks between two hex centres
    private static final int R = 8;                        // hex radius in pixels
    private static final double HSP = Math.sqrt(3) * R;    // horizontal spacing
    private static final double VSP = 1.5 * R;             // vertical spacing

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

    public BiomeMapScreen(Screen parent) {
        super(Component.literal("Biome Map"), parent);
    }

    @Override
    protected void init() {
        legendW = this.width >= 420 ? 150 : 0;
        mapX = 12;
        mapY = 36;
        mapW = this.width - 24 - (legendW > 0 ? legendW + 8 : 0);
        mapH = this.height - mapY - 34;
        cols = Math.max(1, (int) ((mapW - 4) / HSP) - 1);
        rows = Math.max(1, (int) ((mapH - 4) / VSP));
        legendX = mapX + mapW + 8;
        cells = new ResourceLocation[cols * rows];
        sample();

        this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal("-"), b -> zoom(1))
                .bounds(mapX, this.height - 28, 22, 20).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal("+"), b -> zoom(-1))
                .bounds(mapX + 26, this.height - 28, 22, 20).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal("Back"), b -> this.onClose())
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

    private double hexCenterX(int col, int row) {
        return mapX + 6 + HSP / 2 + col * HSP + ((row & 1) == 1 ? HSP / 2 : 0);
    }

    private double hexCenterY(int row) {
        return mapY + 6 + R + row * VSP;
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
                double offX = (col - (cols - 1) / 2.0 + ((row & 1) == 1 ? 0.5 : 0)) * step;
                double offZ = (row - (rows - 1) / 2.0) * step * (VSP / HSP);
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

    private void drawHex(GuiGraphics g, double cx, double cy, int radius, int color) {
        double half = Math.sqrt(3) / 2 * radius;
        for (int dy = -radius; dy <= radius; dy++) {
            double w = Math.abs(dy) <= radius / 2.0 ? half : half * (radius - Math.abs(dy)) / (radius / 2.0);
            int x0 = (int) Math.round(cx - w);
            int x1 = (int) Math.round(cx + w);
            if (x1 > x0) {
                g.fill(x0, (int) Math.round(cy) + dy, x1, (int) Math.round(cy) + dy + 1, color);
            }
        }
    }

    private int hoverIndex(double mx, double my) {
        int best = -1;
        double bestDist = (double) R * R;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                double dx = mx - hexCenterX(col, row);
                double dy = my - hexCenterY(row);
                double d = dx * dx + dy * dy;
                if (d < bestDist) {
                    bestDist = d;
                    best = row * cols + col;
                }
            }
        }
        return best;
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
                double cx = hexCenterX(col, row);
                double cy = hexCenterY(row);
                if (id == null) {
                    drawHex(g, cx, cy, R - 1, 0xFF1A1D24);
                    continue;
                }
                counts.merge(id, 1, Integer::sum);
                int color = colorFor(id);
                if (index == hover) {
                    color = Theme.mix(color, 0xFFFFFFFF, 0.4f);
                }
                drawHex(g, cx, cy, R - 1, color);
            }
        }
        // you are here
        int mid = ((rows - 1) / 2) * cols + (cols - 1) / 2;
        double px = hexCenterX(mid % cols, mid / cols);
        double py = hexCenterY(mid / cols);
        Theme.round(g, (int) px - 2, (int) py - 2, 4, 4, 2, 0xFFFFFFFF);

        // legend
        if (legendW > 0) {
            Theme.panel(g, legendX, mapY - 4, legendW, mapH + 8);
            g.drawString(this.font, "Biomes in view", legendX + 8, mapY + 4, Theme.TEXT, false);
            g.drawString(this.font, "1 hex = " + ZOOMS[zoomIndex] + " blocks", legendX + 8, mapY + 16, Theme.MUTED, false);
            List<Map.Entry<ResourceLocation, Integer>> sorted = new ArrayList<>(counts.entrySet());
            sorted.sort((a, b) -> b.getValue() - a.getValue());
            int y = mapY + 34;
            for (Map.Entry<ResourceLocation, Integer> e : sorted) {
                if (y > mapY + mapH - 10) {
                    break;
                }
                g.fill(legendX + 8, y, legendX + 16, y + 8, colorFor(e.getKey()));
                Ui.scrollText(g, this.font, Names.pretty(e.getKey().toString()), legendX + 22, y, legendW - 50,
                        Theme.TEXT, false);
                String n = String.valueOf(e.getValue());
                g.drawString(this.font, n, legendX + legendW - 8 - this.font.width(n), y, Theme.MUTED, false);
                y += 12;
            }
        }
        g.drawString(this.font, "Biome Map", 12, 12, Theme.TEXT, false);
        g.drawString(this.font, "Click a hex to edit that biome. White dot = you.", 12, 24, Theme.MUTED, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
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
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        if (button == 0) {
            int hover = hoverIndex(mx, my);
            if (hover >= 0 && cells[hover] != null) {
                this.minecraft.setScreen(new BiomeForgeScreen(this, cells[hover]));
                return true;
            }
        }
        return false;
    }

    @Override
    protected void scrollPage(int delta) {
        zoom(delta);
    }
}
