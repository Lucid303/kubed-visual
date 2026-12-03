package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The machines of one mod. Pick one to start a new recipe for it: Kubed Visual starts from a copy of one of that
 * machine's existing recipes, so the format is always exactly what the mod expects.
 */
public class ModMachinesScreen extends ForgeScreen {
    private static final int ROW = 20;

    private record MachineRow(String serializerId, String exampleId, int count) {}

    private final String modId;
    private final String presetResult;
    private final Screen home;
    private final List<MachineRow> all = new ArrayList<>();
    private final List<MachineRow> filtered = new ArrayList<>();
    private EditBox searchBox;
    private String lastFilter = "";
    private String awaitingId = null;
    private int page = 0;
    private int perPage = 1;
    private int left;
    private int boxWidth;
    private final int top = 54;

    public ModMachinesScreen(Screen parent, String modId, String presetResult, Screen home) {
        super(Component.literal(Names.modName(modId)), parent);
        this.modId = modId;
        this.presetResult = presetResult;
        this.home = home;
    }

    private void load() {
        all.clear();
        if (this.minecraft == null || this.minecraft.level == null) {
            return;
        }
        Map<String, List<String>> byType = new TreeMap<>();
        for (RecipeHolder<?> holder : this.minecraft.level.getRecipeManager().getRecipes()) {
            ResourceLocation key = BuiltInRegistries.RECIPE_SERIALIZER.getKey(holder.value().getSerializer());
            if (key == null || !key.getNamespace().equals(modId)) {
                continue;
            }
            byType.computeIfAbsent(key.toString(), k -> new ArrayList<>()).add(holder.id().toString());
        }
        for (Map.Entry<String, List<String>> e : byType.entrySet()) {
            List<String> ids = e.getValue();
            ids.sort(String::compareTo);
            all.add(new MachineRow(e.getKey(), ids.get(0), ids.size()));
        }
    }

    @Override
    protected void forgeInit() {
        load();
        String prev = searchBox != null ? searchBox.getValue() : lastFilter;
        boxWidth = Math.min(this.width - 20, 460);
        left = (this.width - boxWidth) / 2;
        perPage = Math.max(1, (this.height - top - 40) / ROW);
        forgetDynamic();
        searchBox = new dev.kubedvisual.KEditBox(this.font, left, 28, 220, 20, Component.literal("Search"));
        searchBox.setHint(Component.literal("Search machines"));
        searchBox.setValue(prev);
        searchBox.setResponder(t -> {
            page = 0;
            applyFilter(t);
            buildList();
        });
        this.addRenderableWidget(searchBox);
        this.setInitialFocus(searchBox);
        applyFilter(prev);
        buildList();
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, this.height - 28, 70, 20).build());
        addPager(this.width / 2, this.height - 28, () -> changePage(-1), () -> changePage(1));
    }

    private void applyFilter(String text) {
        lastFilter = text == null ? "" : text.trim().toLowerCase();
        filtered.clear();
        for (MachineRow m : all) {
            if (lastFilter.isEmpty() || m.serializerId().contains(lastFilter)
                    || Names.pretty(m.serializerId()).toLowerCase().contains(lastFilter)) {
                filtered.add(m);
            }
        }
    }

    private void buildList() {
        clearDynamic();
        page = Math.max(0, Math.min(page, (filtered.size() - 1) / perPage));
        for (int i = 0; i < perPage; i++) {
            int index = page * perPage + i;
            if (index >= filtered.size()) {
                break;
            }
            final MachineRow row = filtered.get(index);
            ItemStack icon = new ItemStack(StationInfo.forType(row.serializerId()).icon());
            addDynamic(new RowButton(left, top + i * ROW, boxWidth, ROW - 2,
                    Names.pretty(row.serializerId()) + "   (" + row.count() + (row.count() == 1 ? " recipe)" : " recipes)"),
                    icon, null, b -> {
                        awaitingId = row.exampleId();
                        PacketDistributor.sendToServer(new RecipeEditPayload("GET_RECIPE", awaitingId, ""));
                        status = "Opening...";
                    }), row.serializerId());
        }
    }

    private void changePage(int delta) {
        int max = Math.max(0, (filtered.size() - 1) / perPage);
        int newPage = Math.max(0, Math.min(max, page + delta));
        if (newPage != page) {
            page = newPage;
            buildList();
        }
    }

    @Override
    protected void scrollPage(int delta) {
        changePage(delta);
    }

    @Override
    public void onRecipeJson(String id, String json) {
        if (!id.equals(awaitingId)) {
            return;
        }
        awaitingId = null;
        status = "";
        try {
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            String type = obj.has("type") ? obj.get("type").getAsString() : "";
            if (GridEditorScreen.supports(type)) {
                this.minecraft.setScreen(new GridEditorScreen(this, obj, null, presetResult, null, home));
            } else {
                this.minecraft.setScreen(new ModRecipeScreen(this, null, obj, presetResult, home));
            }
        } catch (Exception e) {
            status = "Could not open that: " + e.getMessage();
        }
    }

    @Override
    public void onRecipeError(String id, String message) {
        awaitingId = null;
        status = message;
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, StationInfo.recipes(), Names.modName(modId));
        if (all.isEmpty()) {
            g.drawCenteredString(this.font, "This mod has no machine recipes.", this.width / 2, 80, 0xFF8888);
        }
        drawPager(g, this.width / 2, this.height - 28, page, (filtered.size() - 1) / perPage + 1);
        drawStatus(g, left, this.height - 52, boxWidth);
    }
}
