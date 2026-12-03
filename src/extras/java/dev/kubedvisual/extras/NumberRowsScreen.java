package dev.kubedvisual.extras;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import dev.kubedvisual.ForgeScreen;
import dev.kubedvisual.StationInfo;
import dev.kubedvisual.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A screen made of rows: number rows ("name  [type a number]") and button rows ("name  value  [button]").
 * Used by the Enchantment and World Gen editors.
 */
public abstract class NumberRowsScreen extends ForgeScreen {
    protected record Row(String label, Supplier<Integer> get, Consumer<Integer> set, int min, int max) {}

    protected record ButtonRow(String label, Supplier<String> value, String button, String tip, Runnable action) {}

    protected static final int ROW_H = 22;
    protected final List<Row> numberRows = new ArrayList<>();
    protected final List<ButtonRow> buttonRows = new ArrayList<>();
    protected final StationInfo.Info info;
    protected final String subtitle;
    protected int left;
    protected int boxWidth;
    protected final int top = 34;
    private int page = 0;
    private int perPage = 1;
    private boolean requested = false;

    protected NumberRowsScreen(Screen parent, StationInfo.Info info, String subtitle) {
        super(Component.literal(info.name()), parent);
        this.info = info;
        this.subtitle = subtitle;
    }

    protected abstract void sendSave();

    protected abstract void sendRestore();

    protected void requestData() {}

    private int total() {
        return numberRows.size() + buttonRows.size();
    }

    @Override
    protected void init() {
        if (!requested) {
            requested = true;
            requestData();
        }
        boxWidth = Math.min(this.width - 20, 400);
        left = (this.width - boxWidth) / 2;
        perPage = Math.max(1, (this.height - top - 60) / ROW_H);
        page = Math.max(0, Math.min(page, (total() - 1) / perPage));
        for (int i = 0; i < perPage; i++) {
            int index = page * perPage + i;
            if (index >= total()) {
                break;
            }
            int y = top + i * ROW_H;
            if (index < numberRows.size()) {
                final Row row = numberRows.get(index);
                numberBox(left + 230, y + 1, 70, String.valueOf(row.get().get()), false, true,
                        v -> row.set().accept((int) Math.max(row.min(), Math.min(row.max(), v))));
            } else {
                final ButtonRow row = buttonRows.get(index - numberRows.size());
                this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal(row.button()), b -> row.action().run())
                        .bounds(left + 330, y + 1, 70, 18).tooltip(Tooltip.create(Component.literal(row.tip()))).build());
            }
        }

        int by = this.height - 28;
        this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal("Save"), b -> sendSave())
                .bounds(left, by, 70, 20)
                .tooltip(Tooltip.create(Component.literal("Apply to the game. You must leave and re-enter the world."))).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal("Restore"), b -> sendRestore())
                .bounds(left + 74, by, 70, 20)
                .tooltip(Tooltip.create(Component.literal("Put the original values back."))).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, by, 70, 20).build());
        addPager(this.width - 144, by, () -> changePage(-1), () -> changePage(1));
    }

    private void changePage(int delta) {
        int max = Math.max(0, (total() - 1) / perPage);
        int newPage = Math.max(0, Math.min(max, page + delta));
        if (newPage != page) {
            page = newPage;
            this.rebuildWidgets();
        }
    }

    @Override
    protected void scrollPage(int delta) {
        changePage(delta);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, info, subtitle);
        for (int i = 0; i < perPage; i++) {
            int index = page * perPage + i;
            if (index >= total()) {
                break;
            }
            int y = top + i * ROW_H;
            if (index < numberRows.size()) {
                Ui.scrollText(g, this.font, numberRows.get(index).label(), left + 4, y + 6, 220, 0xFFFFFF,
                        Ui.inside(mouseX, mouseY, left + 4, y, 220, ROW_H));
            } else {
                ButtonRow row = buttonRows.get(index - numberRows.size());
                g.drawString(this.font, this.font.plainSubstrByWidth(row.label(), 150), left + 4, y + 6, 0xFFFFFF);
                Ui.scrollText(g, this.font, row.value().get(), left + 160, y + 6, 160, 0xAAAAAA,
                        Ui.inside(mouseX, mouseY, left + 160, y, 160, ROW_H));
            }
        }
        drawPager(g, this.width - 144, this.height - 28, page, (total() - 1) / perPage + 1);
        drawStatus(g, left, this.height - 52, boxWidth);
    }
}
