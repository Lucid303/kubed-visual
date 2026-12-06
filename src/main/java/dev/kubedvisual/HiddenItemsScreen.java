package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** Hide items from the JEI / EMI / REI item list. Click an item in the list to show it again. */
public class HiddenItemsScreen extends ForgeScreen {
    private static final int ROW = 20;
    private final List<String> hidden = new ArrayList<>();
    private boolean requested = false;
    private boolean loaded = false;
    private boolean unsaved = false;
    private int left;
    private int boxWidth;
    private int perPage = 1;
    private final int top = 54;

    public HiddenItemsScreen(Screen parent) {
        super(Component.literal("Hide items"), parent);
        this.status = "Loading...";
    }

    @Override
    protected void forgeInit() {
        if (!requested) {
            requested = true;
            PacketDistributor.sendToServer(new RecipeEditPayload("KJS_HIDDEN_GET", "all", ""));
        }
        boxWidth = Math.min(this.width - 20, 460);
        left = (this.width - boxWidth) / 2;
        perPage = Math.max(1, (this.height - top - 46) / ROW);
        forgetDynamic();
        enableSmoothList(left, top, left + boxWidth, top + perPage * ROW);
        buildList();

        int by = this.height - 28;
        this.addRenderableWidget(KButton.of(Component.literal("Hide an item"), b ->
                this.minecraft.setScreen(new ItemPickerScreen(this, "Item to hide", false, id -> {
                    if (!hidden.contains(id)) {
                        hidden.add(id);
                        unsaved = true;
                    }
                    this.minecraft.tell(this::rebuildWidgets);
                }))).bounds(left, by, 100, 20).build());
        this.addRenderableWidget(KButton.of(Component.literal("Save"), b -> {
            JsonArray array = new JsonArray();
            hidden.forEach(array::add);
            PacketDistributor.sendToServer(new RecipeEditPayload("KJS_HIDDEN_SET", "all", array.toString()));
            status = "Saving...";
        }).bounds(left + 104, by, 70, 20).tooltip(Tooltip.create(Component.literal(
                "Write a KubeJS client script. Press F3+T in the game afterwards."))).build());
        this.addRenderableWidget(KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, by, 70, 20).build());
    }

    @Override
    protected void rebuildList() {
        buildList();
    }

    private void buildList() {
        clearDynamic();
        scroll.set(hidden.size(), perPage, ROW);
        for (int i = 0; i <= perPage; i++) {
            int index = scroll.first() + i;
            if (index >= hidden.size()) {
                break;
            }
            final String id = hidden.get(index);
            addDynamic(new RowButton(left, top + i * ROW, boxWidth, ROW - 2, "Show again:   " + Names.prettyWithMod(id), b -> {
                hidden.remove(id);
                unsaved = true;
                this.rebuildWidgets();
            }), id);
        }
    }

    @Override
    public void onData(String kind, String id, String data) {
        if (kind.equals("KJS_HIDDEN") && !loaded) {
            try {
                hidden.clear();
                for (JsonElement e : JsonParser.parseString(data).getAsJsonArray()) {
                    hidden.add(e.getAsString());
                }
                loaded = true;
                status = "";
                this.rebuildWidgets();
            } catch (Exception e) {
                status = "Could not read the list: " + e.getMessage();
            }
        }
    }

    @Override
    public void onServerResult(boolean ok, String message) {
        status = message;
        if (ok) {
            unsaved = false;
        }
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, new StationInfo.Info("Hide items", Items.BARRIER, 0xFF8A2A2A),
                "Take items out of the JEI / EMI / REI list");
        g.drawString(this.font, "Hidden items can still be crafted and used. Click one to show it again.", left, 36, Theme.MUTED, false);
        if (loaded && hidden.isEmpty()) {
            g.drawCenteredString(this.font, "Nothing hidden. Press Hide an item.", this.width / 2, 80, 0xAAAAAA);
        }
        drawStatus(g, left, this.height - 42, boxWidth - 90);
        if (unsaved) {
            g.drawString(this.font, "* not saved yet", left + boxWidth - 80, 36, 0xFF8888);
        }
    }
}
