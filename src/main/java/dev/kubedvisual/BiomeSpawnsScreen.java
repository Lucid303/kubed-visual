package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.neoforge.network.PacketDistributor;

/** Which mobs spawn in one biome, in which group, how often and how many. */
public class BiomeSpawnsScreen extends ForgeScreen {
    private static final int ROW = 22;
    private static final String[] CATEGORIES = {"monster", "creature", "ambient", "axolotls",
            "underground_water_creature", "water_creature", "water_ambient", "misc"};

    private sealed interface Row permits Header, Entry {}

    private record Header(String category) implements Row {}

    private record Entry(String category, JsonObject entry) implements Row {}

    private final ResourceLocation biomeId;
    private JsonObject spawners = null;
    private final List<Row> rows = new ArrayList<>();
    private boolean requested = false;
    private int page = 0;
    private int perPage = 1;
    private int left;
    private int boxWidth;
    private final int top = 34;

    public BiomeSpawnsScreen(Screen parent, ResourceLocation biomeId) {
        super(Component.literal("Spawns"), parent);
        this.biomeId = biomeId;
    }

    private JsonArray list(String category) {
        if (!spawners.has(category) || !spawners.get(category).isJsonArray()) {
            spawners.add(category, new JsonArray());
        }
        return spawners.getAsJsonArray(category);
    }

    private void buildRows() {
        rows.clear();
        if (spawners == null) {
            return;
        }
        for (String c : CATEGORIES) {
            rows.add(new Header(c));
            for (JsonElement e : list(c)) {
                rows.add(new Entry(c, e.getAsJsonObject()));
            }
        }
    }

    private void changed() {
        buildRows();
        this.rebuildWidgets();
    }

    private static ItemStack eggOf(String type) {
        ResourceLocation rl = ResourceLocation.tryParse(type);
        EntityType<?> t = rl == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null);
        SpawnEggItem egg = t == null ? null : SpawnEggItem.byId(t);
        return egg == null ? new ItemStack(Items.BONE) : new ItemStack(egg);
    }

    @Override
    protected void init() {
        if (!requested) {
            requested = true;
            PacketDistributor.sendToServer(new RecipeEditPayload("SPAWN_GET", biomeId.toString(), ""));
        }
        boxWidth = Math.min(this.width - 20, 460);
        left = (this.width - boxWidth) / 2;
        perPage = Math.max(1, (this.height - top - 56) / ROW);
        page = Math.max(0, Math.min(page, (rows.size() - 1) / perPage));

        for (int i = 0; i < perPage; i++) {
            int index = page * perPage + i;
            if (index >= rows.size()) {
                break;
            }
            int y = top + i * ROW;
            switch (rows.get(index)) {
                case Header h -> this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal("Add mob"), b -> {
                    List<String> ids = new ArrayList<>();
                    BuiltInRegistries.ENTITY_TYPE.stream().filter(EntityType::canSummon)
                            .forEach(t -> ids.add(BuiltInRegistries.ENTITY_TYPE.getKey(t).toString()));
                    ids.sort(String::compareTo);
                    this.minecraft.setScreen(new IdPickerScreen(this, "Add a mob", ids, type -> {
                        JsonObject e = new JsonObject();
                        e.addProperty("type", type);
                        e.addProperty("weight", 10);
                        e.addProperty("minCount", 1);
                        e.addProperty("maxCount", 3);
                        list(h.category()).add(e);
                        changed();
                    }, id -> Names.display("entity", id)));
                }).bounds(left + 150, y + 2, 64, 16).tooltip(Tooltip.create(Component.literal("Let another mob spawn in this group."))).build());
                case Entry en -> {
                    JsonObject o = en.entry();
                    numberBox(left + 250, y + 3, 36, o.has("weight") ? o.get("weight").getAsString() : "1", false, false,
                            v -> o.addProperty("weight", (int) Math.max(1, Math.min(1000, v))));
                    numberBox(left + 292, y + 3, 30, o.has("minCount") ? o.get("minCount").getAsString() : "1", false, false,
                            v -> o.addProperty("minCount", (int) Math.max(1, Math.min(64, v))));
                    numberBox(left + 328, y + 3, 30, o.has("maxCount") ? o.get("maxCount").getAsString() : "1", false, false,
                            v -> o.addProperty("maxCount", (int) Math.max(1, Math.min(64, v))));
                    this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal("X"), b -> {
                        list(en.category()).remove(o);
                        changed();
                    }).bounds(left + 364, y + 3, 18, 16).tooltip(Tooltip.create(Component.literal("Stop this mob spawning here."))).build());
                }
            }
        }

        int by = this.height - 28;
        this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal("Save"), b -> save())
                .bounds(left, by, 70, 20).tooltip(Tooltip.create(Component.literal(
                        "Apply to the game. You must leave and re-enter the world."))).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal("Restore"), b -> {
            PacketDistributor.sendToServer(new RecipeEditPayload("SPAWN_RESTORE", biomeId.toString(), ""));
            status = "Putting the original back...";
        }).bounds(left + 74, by, 70, 20).tooltip(Tooltip.create(Component.literal("Put the original spawns back."))).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.builder(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, by, 70, 20).build());
        addPager(this.width - 144, by, () -> changePage(-1), () -> changePage(1));
    }

    private void save() {
        if (spawners == null) {
            return;
        }
        PacketDistributor.sendToServer(new RecipeEditPayload("SPAWN_SET", biomeId.toString(), spawners.toString()));
        status = "Saving...";
    }

    private void changePage(int delta) {
        int max = Math.max(0, (rows.size() - 1) / perPage);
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
    public void onData(String kind, String id, String data) {
        if (!id.equals(biomeId.toString())) {
            return;
        }
        if (kind.equals("SPAWN")) {
            try {
                spawners = JsonParser.parseString(data).getAsJsonObject();
                buildRows();
                status = "";
                this.rebuildWidgets();
            } catch (Exception e) {
                status = "Could not read this biome: " + e.getMessage();
            }
        } else if (kind.equals("SPAWN_ERROR")) {
            status = data;
        }
    }

    @Override
    protected void drawUnderWidgets(GuiGraphics g, int mouseX, int mouseY) {
        for (int i = 0; i < perPage; i++) {
            int index = page * perPage + i;
            if (index >= rows.size()) {
                break;
            }
            if (rows.get(index) instanceof Header) {
                g.fill(left, top + i * ROW, left + boxWidth, top + i * ROW + ROW - 2, 0x60FFFFFF);
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, StationInfo.biome(), Names.display("biome", biomeId.toString()) + " - mobs");
        if (spawners == null) {
            g.drawCenteredString(this.font, status.isEmpty() ? "Loading..." : status, this.width / 2, 60, 0xFFFFFF);
            return;
        }
        for (int i = 0; i < perPage; i++) {
            int index = page * perPage + i;
            if (index >= rows.size()) {
                break;
            }
            int y = top + i * ROW;
            switch (rows.get(index)) {
                case Header h -> {
                    g.drawString(this.font, Names.pretty(h.category()), left + 4, y + 7, 0xFFFFFF);
                    g.drawString(this.font, "chance", left + 252, y + 7, 0xBBBBBB);
                    g.drawString(this.font, "min", left + 296, y + 7, 0xBBBBBB);
                    g.drawString(this.font, "max", left + 332, y + 7, 0xBBBBBB);
                }
                case Entry en -> {
                    String type = en.entry().has("type") ? en.entry().get("type").getAsString() : "?";
                    g.renderItem(eggOf(type), left + 4, y + 3);
                    Ui.scrollText(g, this.font, Names.display("entity", type), left + 24, y + 7, 210, 0xFFFFFF,
                            Ui.inside(mouseX, mouseY, left + 24, y, 210, ROW));
                }
            }
        }
        if (rows.isEmpty()) {
            g.drawCenteredString(this.font, "No spawn information in this biome.", this.width / 2, 70, 0xAAAAAA);
        }
        drawPager(g, this.width - 144, this.height - 28, page, (rows.size() - 1) / perPage + 1);
        drawStatus(g, left, this.height - 52, boxWidth);
    }
}
