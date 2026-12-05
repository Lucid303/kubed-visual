package dev.kubedvisual;

import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** A page of cards that opens the parts of one forge (for example World: Biomes, Structures, Ores, Map). */
public class SectionScreen extends ForgeScreen {
    private final StationInfo.Info info;
    private final String subtitle;
    private final List<Modules.Tile> tiles;
    private int left;
    private int cols;
    private int cardW;
    private int cardH;
    private int gridY;
    private static final int GAP = 6;

    public SectionScreen(Screen parent, StationInfo.Info info, String subtitle, List<Modules.Tile> tiles) {
        super(Component.literal(info.name()), parent);
        this.info = info;
        this.subtitle = subtitle;
        this.tiles = tiles;
    }

    @Override
    protected void forgeInit() {
        int boxWidth = Math.min(this.width - 20, 520);
        left = (this.width - boxWidth) / 2;
        cols = boxWidth >= 360 ? 2 : 1;
        cardW = (boxWidth - GAP * (cols - 1)) / cols;
        int rows = (tiles.size() + cols - 1) / cols;
        gridY = 56;
        cardH = Mth.clamp((this.height - gridY - 40 - GAP * (rows - 1)) / Math.max(1, rows), 34, 52);
        this.addRenderableWidget(KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, this.height - 28, 70, 20).build());
    }

    private int cardX(int i) {
        return left + (i % cols) * (cardW + GAP);
    }

    private int cardY(int i) {
        return gridY + (i / cols) * (cardH + GAP);
    }

    @Override
    protected void drawUnderWidgets(GuiGraphics g, int mx, int my) {
        for (int i = 0; i < tiles.size(); i++) {
            int x = cardX(i);
            int y = cardY(i);
            boolean hot = Ui.inside(mx, my, x, y, cardW, cardH);
            Theme.card(g, x, y, cardW, cardH, hot);
            int box = Math.min(28, cardH - 10);
            Theme.round(g, x + 6, y + (cardH - box) / 2, box, box, 5, Theme.BG);
            g.renderItem(new ItemStack(tiles.get(i).icon()), x + 6 + (box - 16) / 2, y + (cardH - box) / 2 + (box - 16) / 2);
            int tx = x + 6 + box + 7;
            g.drawString(this.font, tiles.get(i).label(), tx, y + 8, Theme.TEXT, false);
            Ui.scrollText(g, this.font, tiles.get(i).hint(), tx, y + 21, cardW - (tx - x) - 6, Theme.MUTED, hot);
        }
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, info, subtitle);
    }

    @Override
    public boolean forgeMouseClicked(double mx, double my, int button) {
        if (super.forgeMouseClicked(mx, my, button)) {
            return true;
        }
        if (button == 0) {
            for (int i = 0; i < tiles.size(); i++) {
                if (Ui.inside(mx, my, cardX(i), cardY(i), cardW, cardH)) {
                    this.minecraft.setScreen(tiles.get(i).opener().apply(this));
                    return true;
                }
            }
        }
        return false;
    }
}
