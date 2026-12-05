package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** Every biome a mob spawns in, with the spawn rule. Click a biome to change its spawns. */
public class MobSpawnsScreen extends ForgeScreen {
    private static final int ROW = 20;
    private final String mobId;
    private final List<String[]> rows = new ArrayList<>();   // biome id, text
    private boolean requested = false;
    private boolean loaded = false;
    private int left;
    private int boxWidth;
    private int perPage = 1;
    private final int top = 54;

    public MobSpawnsScreen(Screen parent, String mobId) {
        super(Component.literal("Where it spawns"), parent);
        this.mobId = mobId;
        this.status = "Loading...";
    }

    @Override
    protected void forgeInit() {
        if (!requested) {
            requested = true;
            PacketDistributor.sendToServer(new RecipeEditPayload("MOB_WHERE", mobId, ""));
        }
        boxWidth = Math.min(this.width - 20, 460);
        left = (this.width - boxWidth) / 2;
        perPage = Math.max(1, (this.height - top - 40) / ROW);
        forgetDynamic();
        enableSmoothList(left, top, left + boxWidth, top + perPage * ROW);
        buildList();
        this.addRenderableWidget(KButton.of(Component.literal("Add to a biome"), b -> {
            List<String> ids = new ArrayList<>();
            if (this.minecraft != null && this.minecraft.level != null) {
                this.minecraft.level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                        .keySet().forEach(k -> ids.add(k.toString()));
            }
            ids.sort(String::compareTo);
            this.minecraft.setScreen(new IdPickerScreen(this, "Pick a biome", ids, id ->
                    this.minecraft.tell(() -> this.minecraft.setScreen(new BiomeSpawnsScreen(this, ResourceLocation.parse(id)))),
                    id -> Names.display("biome", id)));
        }).bounds(left, this.height - 28, 110, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                        "Pick a biome, then press Add mob there."))).build());
        this.addRenderableWidget(KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, this.height - 28, 70, 20).build());
    }

    @Override
    protected void rebuildList() {
        buildList();
    }

    private void buildList() {
        clearDynamic();
        scroll.set(rows.size(), perPage, ROW);
        for (int i = 0; i <= perPage; i++) {
            int index = scroll.first() + i;
            if (index >= rows.size()) {
                break;
            }
            final String biome = rows.get(index)[0];
            addDynamic(new RowButton(left, top + i * ROW, boxWidth, ROW - 2, rows.get(index)[1],
                    b -> this.minecraft.setScreen(new BiomeSpawnsScreen(this, ResourceLocation.parse(biome)))), biome);
        }
    }

    @Override
    public void onData(String kind, String id, String data) {
        if (!id.equals(mobId)) {
            return;
        }
        if (kind.equals("MOB_WHERE")) {
            try {
                rows.clear();
                JsonObject all = JsonParser.parseString(data).getAsJsonObject();
                for (Map.Entry<String, JsonElement> e : all.entrySet()) {
                    JsonArray list = e.getValue().getAsJsonArray();
                    JsonObject first = list.get(0).getAsJsonObject();
                    String text = Names.display("biome", e.getKey()) + "   weight " + first.get("weight").getAsInt()
                            + "   groups of " + first.get("min").getAsInt() + "-" + first.get("max").getAsInt()
                            + "   (" + first.get("category").getAsString().replace('_', ' ') + ")";
                    rows.add(new String[] {e.getKey(), text});
                }
                rows.sort((a, b) -> a[1].compareToIgnoreCase(b[1]));
                loaded = true;
                status = "";
                this.rebuildWidgets();
            } catch (Exception ex) {
                status = "Could not read the spawn list: " + ex.getMessage();
            }
        } else if (kind.equals("MOB_WHERE_ERROR")) {
            status = data;
        }
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, new StationInfo.Info("Where it spawns", Items.ZOMBIE_SPAWN_EGG, 0xFF3F7F3F),
                Names.display("entity", mobId));
        g.drawString(this.font, "Click a biome to change this mob's spawn there.", left, 36, Theme.MUTED, false);
        if (loaded && rows.isEmpty()) {
            g.drawCenteredString(this.font, "This mob does not spawn naturally in any biome.", this.width / 2, 80, 0xAAAAAA);
        }
        drawStatus(g, left, this.height - 42, boxWidth);
    }
}
