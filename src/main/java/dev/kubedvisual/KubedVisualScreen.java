package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** The main Kubed Visual screen: an icon rail on the left and one card per module. */
public class KubedVisualScreen extends ForgeScreen {
    private static final int GAP = 6;

    private final List<Modules.Tile> tiles = new ArrayList<>();
    private int mainX;
    private int mainW;
    private int cols;
    private int cardW;
    private int cardH;
    private int gridY;

    public KubedVisualScreen() {
        super(Component.literal("Kubed Visual"), null);
    }

    @Override
    protected void forgeInit() {
        tiles.clear();
        tiles.addAll(Modules.tiles());

        mainX = 10;
        mainW = this.width - mainX - 10;
        cols = mainW >= 360 ? 3 : 2;
        cardW = (mainW - GAP * (cols - 1)) / cols;
        int rows = (tiles.size() + cols - 1) / cols;
        gridY = 62;
        int avail = this.height - gridY - 34;
        cardH = Mth.clamp((avail - GAP * (rows - 1)) / rows, 34, 52);

        int bw = 84;
        int by = 14;
        int right = this.width - 10;
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Reset all"),
                b -> this.minecraft.setScreen(new ConfirmScreen(this, "Reset all", Items.TNT, 0xFF8A2A2A,
                        java.util.List.of("This removes every change you made: recipes, loot, tags, colours,",
                                "structures, enchantments and world generation.",
                                "A backup zip is saved first in the kubedvisual-exports folder."),
                        "Yes, put everything back to normal", "RESET_ALL")))
                .bounds(right - bw, by, bw, 18).tooltip(Tooltip.create(Component.literal(
                        "Undo every change and put everything back to normal. A backup is saved first."))).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Pack Export"), b -> {
            PacketDistributor.sendToServer(new RecipeEditPayload("EXPORT_PACK", "", ""));
            status = "Exporting...";
        }).bounds(right - bw * 2 - 4, by, bw, 18).tooltip(Tooltip.create(Component.literal(
                "Bundle every change into one zip file you can share with your modpack."))).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("KubeJS Export"), b -> {
            PacketDistributor.sendToServer(new RecipeEditPayload("EXPORT_KUBEJS", "", ""));
            status = "Writing KubeJS files...";
        }).bounds(right - bw * 3 - 8, by, bw, 18).tooltip(Tooltip.create(Component.literal(
                "Write your recipe changes as a KubeJS script, and your loot / tag changes into kubejs/data."))).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Close"), b -> this.onClose())
                .bounds(this.width - 78, this.height - 28, 70, 20).build());
    }

    private int cardX(int i) {
        return mainX + (i % cols) * (cardW + GAP);
    }

    private int cardY(int i) {
        return gridY + (i / cols) * (cardH + GAP);
    }

    @Override
    protected void drawUnderWidgets(GuiGraphics g, int mx, int my) {
        // title
        g.pose().pushPose();
        g.pose().scale(1.6f, 1.6f, 1.0f);
        g.drawString(this.font, "Kubed Visual", (int) (mainX / 1.6f), (int) (14 / 1.6f), Theme.TEXT, false);
        g.pose().popPose();
        g.drawString(this.font, "A visual editor for your modpack. Exports as KubeJS.", mainX, 36, Theme.MUTED, false);
        g.drawString(this.font, "Pick a forge", mainX, 50, Theme.MUTED, false);

        // cards
        for (int i = 0; i < tiles.size(); i++) {
            int x = cardX(i);
            int y = cardY(i);
            boolean hot = Ui.inside(mx, my, x, y, cardW, cardH);
            Theme.card(g, x, y, cardW, cardH, hot);
            int iconBox = Math.min(28, cardH - 10);
            Theme.round(g, x + 6, y + (cardH - iconBox) / 2, iconBox, iconBox, 5, Theme.BG);
            g.renderItem(new ItemStack(tiles.get(i).icon()), x + 6 + (iconBox - 16) / 2,
                    y + (cardH - iconBox) / 2 + (iconBox - 16) / 2);
            int tx = x + 6 + iconBox + 7;
            int maxText = cardW - (tx - x) - 6;
            g.drawString(this.font, tiles.get(i).label(), tx, y + 8, Theme.TEXT, false);
            Ui.scrollText(g, this.font, tiles.get(i).hint(), tx, y + 21, maxText, Theme.MUTED, hot);
        }
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        drawStatus(g, mainX, this.height - 28, this.width - mainX - 100);
    }

    @Override
    public boolean forgeMouseClicked(double mx, double my, int button) {
        if (super.forgeMouseClicked(mx, my, button)) {
            return true;
        }
        if (button != 0) {
            return false;
        }
        for (int i = 0; i < tiles.size(); i++) {
            if (Ui.inside(mx, my, cardX(i), cardY(i), cardW, cardH)) {
                open(tiles.get(i));
                return true;
            }
        }
        return false;
    }

    private void open(Modules.Tile tile) {
        this.minecraft.setScreen(tile.opener().apply(this));
    }
}
