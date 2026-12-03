package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

/** "Mods": the installed mods that add their own machine recipes. Pick one to see its machines. */
public class ModListScreen extends ForgeScreen {
    private static final int ROW = 20;

    private record ModRow(String id, String name, int machines) {}

    private final String presetResult;
    private final Screen home;
    private final List<ModRow> all = new ArrayList<>();
    private final List<ModRow> filtered = new ArrayList<>();
    private EditBox searchBox;
    private String lastFilter = "";
    private int page = 0;
    private int perPage = 1;
    private int left;
    private int boxWidth;
    private final int top = 54;

    public ModListScreen(Screen parent, String presetResult, Screen home) {
        super(Component.literal("Mods"), parent);
        this.presetResult = presetResult;
        this.home = home;
    }

    private void load() {
        all.clear();
        if (this.minecraft == null || this.minecraft.level == null) {
            return;
        }
        Map<String, java.util.Set<String>> machinesByMod = new TreeMap<>();
        for (RecipeHolder<?> holder : this.minecraft.level.getRecipeManager().getRecipes()) {
            ResourceLocation key = BuiltInRegistries.RECIPE_SERIALIZER.getKey(holder.value().getSerializer());
            if (key == null || key.getNamespace().equals("minecraft") || key.getNamespace().equals("kubedvisual")) {
                continue;
            }
            machinesByMod.computeIfAbsent(key.getNamespace(), k -> new java.util.TreeSet<>()).add(key.toString());
        }
        for (Map.Entry<String, java.util.Set<String>> e : machinesByMod.entrySet()) {
            all.add(new ModRow(e.getKey(), Names.modName(e.getKey()), e.getValue().size()));
        }
        all.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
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
        searchBox.setHint(Component.literal("Search mods"));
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
        for (ModRow m : all) {
            if (lastFilter.isEmpty() || m.name().toLowerCase().contains(lastFilter) || m.id().contains(lastFilter)) {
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
            final ModRow row = filtered.get(index);
            ItemStack icon = new ItemStack(StationInfo.forType(row.id() + ":machine").icon());
            addDynamic(new RowButton(left, top + i * ROW, boxWidth, ROW - 2,
                    row.name() + "   (" + row.machines() + (row.machines() == 1 ? " machine)" : " machines)"), icon, null,
                    b -> this.minecraft.setScreen(new ModMachinesScreen(this, row.id(), presetResult, home))), row.id());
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
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, StationInfo.recipes(), "Pick a mod");
        if (all.isEmpty()) {
            g.drawCenteredString(this.font, "No mods with their own machines were found.", this.width / 2, 80, 0xFF8888);
        }
        drawPager(g, this.width / 2, this.height - 28, page, (filtered.size() - 1) / perPage + 1);
    }
}
