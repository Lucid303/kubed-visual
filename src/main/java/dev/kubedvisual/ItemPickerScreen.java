package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A full-screen "pick one item" window. Used by the loot and structure editors. */
public class ItemPickerScreen extends ForgeScreen {
    private static final int CELL = 20;

    private final String heading;
    private final boolean blocksOnly;
    private final Consumer<String> onPick;
    private EditBox searchBox;
    private final List<ItemStack> filtered = new ArrayList<>();
    private String lastSearch = "";
    private int cols = 1;
    private int rows = 1;
    private int gx;
    private final int gy = 52;

    public ItemPickerScreen(Screen parent, String heading, boolean blocksOnly, Consumer<String> onPick) {
        super(Component.literal(heading), parent);
        this.heading = heading;
        this.blocksOnly = blocksOnly;
        this.onPick = onPick;
    }

    @Override
    protected void forgeInit() {
        String prev = searchBox != null ? searchBox.getValue() : lastSearch;
        cols = Math.max(1, Math.min(22, (this.width - 20) / CELL));
        rows = Math.max(1, (this.height - gy - 36) / CELL);
        gx = (this.width - cols * CELL) / 2;
        enableSmoothList(gx, gy, gx + cols * CELL, gy + rows * CELL);

        searchBox = new dev.kubedvisual.KEditBox(this.font, this.width / 2 - 100, 26, 200, 20, Component.literal("Search"));
        searchBox.setHint(Component.literal("Search  (try @minecraft)"));
        searchBox.setValue(prev);
        searchBox.setResponder(t -> {
            scroll.reset();
            applyFilter(t);
        });
        this.addRenderableWidget(searchBox);
        this.setInitialFocus(searchBox);

        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, this.height - 28, 70, 20).build());
        if (blocksOnly) {
            this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Air (remove)"), b -> choose("minecraft:air"))
                    .bounds(10, this.height - 28, 90, 20).build());
        }
        applyFilter(prev);
    }

    private void applyFilter(String text) {
        lastSearch = text == null ? "" : text;
        SearchFilter f = SearchFilter.parse(lastSearch, GridEditorScreen.namespaces());
        filtered.clear();
        for (ItemStack s : GridEditorScreen.allItems()) {
            if (blocksOnly && !(s.getItem() instanceof BlockItem)) {
                continue;
            }
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(s.getItem());
            if (f.matches(key, s.getHoverName().getString())) {
                filtered.add(s);
            }
        }
        scroll.set(totalRows(), rows, CELL);
    }

    private int totalRows() {
        return (filtered.size() + cols - 1) / cols;
    }

    private void choose(String id) {
        onPick.accept(id);
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, new StationInfo.Info(heading, Items.COMPASS, 0xFF555555),
                "Click an item");
        ItemStack hover = ItemStack.EMPTY;
        int firstRow = scroll.first();
        int off = scroll.pixelOffset();
        Ui.scissor(g, gx, gy, gx + cols * CELL, gy + rows * CELL);
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c < cols; c++) {
                int index = (firstRow + r) * cols + c;
                if (index >= filtered.size()) {
                    break;
                }
                ItemStack s = filtered.get(index);
                int x = gx + c * CELL;
                int y = gy + r * CELL - off;
                Ui.slot(g, x, y, CELL - 2);
                g.renderItem(s, x + 1, y + 1);
                if (mouseY >= gy && mouseY < gy + rows * CELL && Ui.inside(mouseX, mouseY, x, y, CELL - 2, CELL - 2)) {
                    hover = s;
                }
            }
        }
        Ui.scissorOff(g);
        if (!hover.isEmpty()) {
            g.renderTooltip(this.font, hover.getHoverName(), mouseX, mouseY);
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
                    ItemStack s = filtered.get(index);
                    if (blocksOnly && s.getItem() instanceof BlockItem blockItem) {
                        choose(BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()).toString());
                    } else {
                        choose(GridEditorScreen.keyOf(s));
                    }
                    return true;
                }
            }
        }
        return false;
    }
}
