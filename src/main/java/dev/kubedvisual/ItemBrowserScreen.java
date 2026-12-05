package dev.kubedvisual;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Recipes: a grid of items. Click one to see every recipe that makes it. */
public class ItemBrowserScreen extends ForgeScreen {
    private static final int CELL = 20;

    private EditBox searchBox;
    private Map<ResourceLocation, RecipeData.Info> data = new TreeMap<>();
    private final List<RecipeData.Info> filtered = new ArrayList<>();
    private int cols = 1;
    private int rows = 1;
    private int gx;
    private final int gy = 62;
    private int seenRecipeVersion = -1;
    private int seenStationVersion = -1;
    private String lastFilter = "";

    public ItemBrowserScreen(Screen parent) {
        super(Component.literal("Recipes"), parent);
    }

    @Override
    protected void forgeInit() {
        String prev = searchBox != null ? searchBox.getValue() : lastFilter;
        if (this.minecraft != null && this.minecraft.level != null) {
            data = RecipeData.build(this.minecraft.level);
        }
        seenRecipeVersion = ClientState.recipeVersion;
        seenStationVersion = StationClient.version;

        cols = Math.max(1, Math.min(22, (this.width - 20) / CELL));
        rows = Math.max(1, (this.height - gy - 36) / CELL);
        gx = (this.width - cols * CELL) / 2;
        enableSmoothList(gx, gy, gx + cols * CELL, gy + rows * CELL);

        searchBox = new dev.kubedvisual.KEditBox(this.font, this.width / 2 - 110, 26, 220, 20, Component.literal("Search"));
        searchBox.setMaxLength(100);
        searchBox.setHint(Component.literal("Search  (try @minecraft)"));
        searchBox.setValue(prev);
        searchBox.setResponder(text -> {
            scroll.reset();
            applyFilter(text);
        });
        this.addRenderableWidget(searchBox);
        this.setInitialFocus(searchBox);

        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("New recipe"),
                b -> this.minecraft.setScreen(new RecipeTypeChooserScreen(this, null)))
                .bounds(10, this.height - 28, 100, 20).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, this.height - 28, 70, 20).build());
        applyFilter(prev);
    }

    private void applyFilter(String text) {
        lastFilter = text == null ? "" : text;
        Set<String> namespaces = new HashSet<>();
        for (RecipeData.Info info : data.values()) {
            namespaces.add(info.key().getNamespace());
        }
        SearchFilter f = SearchFilter.parse(lastFilter, namespaces);
        filtered.clear();
        for (RecipeData.Info info : data.values()) {
            if (f.matches(info.key(), info.stack().getHoverName().getString())) {
                filtered.add(info);
            }
        }
        scroll.set(totalRows(), rows, CELL);
    }

    private int totalRows() {
        return (filtered.size() + cols - 1) / cols;
    }

    @Override
    protected void onForgeTick() {
        if (seenRecipeVersion != ClientState.recipeVersion || seenStationVersion != StationClient.version) {
            this.rebuildWidgets();
        }
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, StationInfo.recipes(), "Click an item");
        g.drawCenteredString(this.font, "Tip: @minecraft shows only Minecraft items", this.width / 2, 49, 0xAAAAAA);

        RecipeData.Info hover = null;
        int firstRow = scroll.first();
        int off = scroll.pixelOffset();
        Ui.scissor(g, gx, gy, gx + cols * CELL, gy + rows * CELL);
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c < cols; c++) {
                int index = (firstRow + r) * cols + c;
                if (index >= filtered.size()) {
                    break;
                }
                RecipeData.Info info = filtered.get(index);
                int x = gx + c * CELL;
                int y = gy + r * CELL - off;
                Ui.slot(g, x, y, CELL - 2);
                g.renderItem(info.stack(), x + 1, y + 1);
                if (mouseY >= gy && mouseY < gy + rows * CELL && Ui.inside(mouseX, mouseY, x, y, CELL - 2, CELL - 2)) {
                    hover = info;
                }
            }
        }
        Ui.scissorOff(g);
        if (filtered.isEmpty()) {
            g.drawCenteredString(this.font, "No items found", this.width / 2, this.height / 2, 0xFF5555);
        }
        if (hover != null) {
            int n = hover.total();
            g.renderTooltip(this.font, Component.literal(hover.stack().getHoverName().getString()
                    + "  (" + n + (n == 1 ? " recipe)" : " recipes)")), mouseX, mouseY);
        }
    }

    @Override
    public boolean forgeMouseClicked(double mouseX, double mouseY, int button) {
        if (super.forgeMouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button != 0) {
            return false;
        }
        if (mouseY < gy || mouseY >= gy + rows * CELL) {
            return false;
        }
        int firstRow = scroll.first();
        int off = scroll.pixelOffset();
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c < cols; c++) {
                int index = (firstRow + r) * cols + c;
                if (index >= filtered.size()) {
                    break;
                }
                if (Ui.inside(mouseX, mouseY, gx + c * CELL, gy + r * CELL - off, CELL - 2, CELL - 2)) {
                    RecipeData.Info info = filtered.get(index);
                    this.minecraft.setScreen(new RecipeListScreen(this, info.key(), info.stack()));
                    return true;
                }
            }
        }
        return false;
    }
}
