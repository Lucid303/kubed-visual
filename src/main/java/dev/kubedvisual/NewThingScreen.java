package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** Start a new item, block or fluid: give it an id, or pick one you already made to change it. */
public class NewThingScreen extends ForgeScreen {
    private final String kind;      // newitem, newblock or newfluid
    private final String noun;
    private final List<String> existing = new ArrayList<>();
    private boolean requested = false;
    private EditBox idBox;
    private int x;
    private int w;

    public NewThingScreen(Screen parent, String kind) {
        super(Component.literal("New"), parent);
        this.kind = kind;
        this.noun = kind.equals("newitem") ? "item" : kind.equals("newblock") ? "block" : kind.equals("newadv") ? "advancement" : "fluid";
    }

    private static String clean(String raw) {
        return raw.toLowerCase().trim().replaceAll("[^a-z0-9_]+", "_").replaceAll("^_+|_+$", "");
    }

    @Override
    protected void forgeInit() {
        if (!requested) {
            requested = true;
            PacketDistributor.sendToServer(new RecipeEditPayload("KJS_PROPS_LIST", kind, ""));
        }
        w = Math.min(this.width - 20, 360);
        x = (this.width - w) / 2;
        String prev = idBox != null ? idBox.getValue() : "";
        idBox = new KEditBox(this.font, x, 76, w, 18, Component.literal("id"));
        idBox.setMaxLength(40);
        idBox.setHint(Component.literal("Name of the new " + noun + ", like ruby or magic_dust"));
        idBox.setValue(prev);
        this.addRenderableWidget(idBox);

        this.addRenderableWidget(KButton.of(Component.literal("Create"), b -> {
            String id = clean(idBox.getValue());
            if (id.isEmpty()) {
                status = "Type a name first (letters, numbers and _).";
                return;
            }
            this.minecraft.setScreen(new PropsScreen(this.parent, kind, id));
        }).bounds(x, 100, 90, 20).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                "Make it and set its properties."))).build());

        this.addRenderableWidget(KButton.of(Component.literal("Change one I made"), b -> {
            List<String> ids = new ArrayList<>(existing);
            ids.sort(String::compareTo);
            this.minecraft.setScreen(new IdPickerScreen(this, "Your " + noun + "s", ids, id ->
                    this.minecraft.tell(() -> this.minecraft.setScreen(new PropsScreen(this.parent, kind, id))),
                    id -> (kind.equals("newadv") ? "kubedvisual:" : "kubejs:") + id));
        }).bounds(x + 96, 100, 130, 20).build());

        this.addRenderableWidget(KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, this.height - 28, 70, 20).build());
    }

    @Override
    public void onData(String dataKind, String id, String data) {
        if (dataKind.equals("KJS_PROPS_LIST") && id.equals(kind)) {
            try {
                existing.clear();
                for (JsonElement e : JsonParser.parseString(data).getAsJsonArray()) {
                    existing.add(e.getAsString());
                }
            } catch (Exception ignored) {
                // no list
            }
        }
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, new StationInfo.Info("New " + noun,
                kind.equals("newfluid") ? Items.WATER_BUCKET : kind.equals("newblock") ? Items.STONE
                        : kind.equals("newadv") ? Items.GOLDEN_APPLE : Items.IRON_INGOT,
                0xFF3F6FB5), kind.equals("newadv") ? "A data file in the Kubed Visual data pack" : "Made with a KubeJS startup script");
        g.drawString(this.font, "What should the new " + noun + " be called (its id)?", x, 62, Theme.TEXT, false);
        String shownId = clean(idBox.getValue()).isEmpty() ? "..." : clean(idBox.getValue());
        g.drawString(this.font, "It will be " + (kind.equals("newadv") ? "kubedvisual:" : "kubejs:") + shownId,
                x, 126, Theme.MUTED, false);
        g.drawString(this.font, existing.size() + (kind.equals("newadv") ? " made so far. Type /reload after you save." : " made so far. The game needs a restart after you save."), x, 138, Theme.MUTED, false);
        drawStatus(g, x, this.height - 42, w);
    }
}
