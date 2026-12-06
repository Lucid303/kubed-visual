package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.kubedvisual.extras.GenScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** World Gen: every structure and every ore or other generated feature in one searchable list. */
public class WorldGenScreen extends ForgeScreen {
    private static final int ROW = 20;
    private final List<String[]> all = new ArrayList<>();        // {"structure" or "feature", id}
    private final List<String[]> filtered = new ArrayList<>();
    private EditBox searchBox;
    private String lastFilter = "";
    private int mode = 0;                                         // 0 all, 1 structures, 2 ores and features
    private int perPage = 1;
    private int left;
    private int boxWidth;
    private final int top = 54;
    private boolean requested = false;
    private boolean gotStructures = false;
    private boolean gotFeatures = false;
    private final java.util.Set<String> inBiome = new java.util.HashSet<>();
    private String biomeId = null;

    public WorldGenScreen(Screen parent) {
        super(Component.literal("World Gen"), parent);
        this.status = "Loading...";
    }

    @Override
    protected void forgeInit() {
        if (!requested) {
            requested = true;
            PacketDistributor.sendToServer(new RecipeEditPayload("STRUCT_LIST", "", ""));
            PacketDistributor.sendToServer(new RecipeEditPayload("GEN_LIST", "", ""));
        }
        String prev = searchBox != null ? searchBox.getValue() : lastFilter;
        boxWidth = Math.min(this.width - 20, 460);
        left = (this.width - boxWidth) / 2;
        perPage = Math.max(1, (this.height - top - 40) / ROW);
        forgetDynamic();
        enableSmoothList(left, top, left + boxWidth, top + perPage * ROW);
        searchBox = new KEditBox(this.font, left, 28, 200, 20, Component.literal("Search"));
        searchBox.setHint(Component.literal("Search  (try @minecraft, village, ore)"));
        searchBox.setValue(prev);
        searchBox.setResponder(t -> {
            scroll.reset();
            applyFilter(t);
            buildList();
        });
        this.addRenderableWidget(searchBox);
        this.setInitialFocus(searchBox);

        String[] labels = {"All", "Structures", "Ores & features"};
        int bx = left + 206;
        for (int i = 0; i < labels.length; i++) {
            final int which = i;
            int bw = i == 2 ? 100 : 64;
            this.addRenderableWidget(KButton.of(Component.literal((mode == i ? "> " : "") + labels[i]), b -> {
                mode = which;
                scroll.reset();
                this.rebuildWidgets();
            }).bounds(bx, 28, bw, 20).build());
            bx += bw + 4;
        }
        applyFilter(prev);
        buildList();
        this.addRenderableWidget(KButton.of(Component.literal(biomeId == null ? "Only in a biome"
                : "In " + Names.display("biome", biomeId) + "  (clear)"), b -> {
            if (biomeId != null) {
                biomeId = null;
                inBiome.clear();
                scroll.reset();
                this.rebuildWidgets();
                return;
            }
            List<String> ids = new ArrayList<>();
            if (this.minecraft.level != null) {
                this.minecraft.level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                        .keySet().forEach(k -> ids.add(k.toString()));
            }
            ids.sort(String::compareTo);
            this.minecraft.setScreen(new IdPickerScreen(this, "Pick a biome", ids, id -> {
                biomeId = id;
                inBiome.clear();
                PacketDistributor.sendToServer(new RecipeEditPayload("WORLDGEN_IN", id, ""));
                status = "Loading...";
                this.minecraft.tell(this::rebuildWidgets);
            }, id -> Names.display("biome", id)));
        }).bounds(left, this.height - 28, 170, 20).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                "Show only the structures and ores that generate in one biome."))).build());
        this.addRenderableWidget(KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, this.height - 28, 70, 20).build());
    }

    private void applyFilter(String text) {
        lastFilter = text == null ? "" : text;
        List<String> namespaces = new ArrayList<>();
        for (String[] e : all) {
            String ns = e[1].substring(0, e[1].indexOf(':'));
            if (!namespaces.contains(ns)) {
                namespaces.add(ns);
            }
        }
        SearchFilter f = SearchFilter.parse(lastFilter, namespaces);
        filtered.clear();
        for (String[] e : all) {
            if (mode == 1 && !e[0].equals("structure") || mode == 2 && !e[0].equals("feature")) {
                continue;
            }
            if (biomeId != null && !inBiome.contains(e[1])) {
                continue;
            }
            ResourceLocation rl = ResourceLocation.tryParse(e[1]);
            if (rl != null && f.matches(rl, rl.getPath().replace('_', ' ').replace('/', ' '))) {
                filtered.add(e);
            }
        }
        filtered.sort((a, b) -> a[0].equals(b[0]) ? a[1].compareTo(b[1]) : a[0].compareTo(b[0]));
    }

    @Override
    protected void rebuildList() {
        buildList();
    }

    private void buildList() {
        clearDynamic();
        scroll.set(filtered.size(), perPage, ROW);
        for (int i = 0; i <= perPage; i++) {
            int index = scroll.first() + i;
            if (index >= filtered.size()) {
                break;
            }
            final String[] e = filtered.get(index);
            boolean structure = e[0].equals("structure");
            addDynamic(new RowButton(left, top + i * ROW, boxWidth, ROW - 2,
                    (structure ? "Structure   " : "Ore / feature   ") + Names.prettyWithMod(e[1]),
                    b -> this.minecraft.setScreen(structure ? new StructureBiomesScreen(this, e[1]) : new GenScreen(this, e[1]))),
                    e[1]);
        }
    }

    @Override
    public void onData(String kind, String id, String data) {
        try {
            if (kind.equals("STRUCT_LIST")) {
                all.removeIf(e -> e[0].equals("structure"));
                JsonObject o = JsonParser.parseString(data).getAsJsonObject();
                for (JsonElement e : o.getAsJsonArray("structures")) {
                    all.add(new String[] {"structure", e.getAsString()});
                }
                gotStructures = true;
            } else if (kind.equals("GEN_LIST")) {
                all.removeIf(e -> e[0].equals("feature"));
                for (JsonElement e : JsonParser.parseString(data).getAsJsonArray()) {
                    all.add(new String[] {"feature", e.getAsString()});
                }
                gotFeatures = true;
            } else if (kind.equals("WORLDGEN_IN") && id.equals(biomeId)) {
                inBiome.clear();
                JsonObject o = JsonParser.parseString(data).getAsJsonObject();
                for (JsonElement e : o.getAsJsonArray("structures")) {
                    inBiome.add(e.getAsString());
                }
                for (JsonElement e : o.getAsJsonArray("features")) {
                    inBiome.add(e.getAsString());
                }
                status = "";
            } else if (kind.equals("WORLDGEN_IN_ERROR")) {
                status = data;
                biomeId = null;
            } else {
                return;
            }
            if (gotStructures && gotFeatures && biomeId == null) {
                status = "";
            }
        } catch (Exception ex) {
            status = "Could not read the list: " + ex.getMessage();
        }
        applyFilter(lastFilter);
        buildList();
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, new StationInfo.Info("World Gen", Items.IRON_ORE, 0xFF3F7F3F),
                "Structures, ores and other features in one list");
        drawStatus(g, left, this.height - 52, boxWidth);
    }
}
