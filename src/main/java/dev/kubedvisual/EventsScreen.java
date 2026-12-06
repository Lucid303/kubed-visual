package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Events: rules like "when a player joins, give them an apple". Each rule has a trigger, an optional thing it applies
 * to, and an action. Saving writes a KubeJS server script (kubejs/server_scripts); type /reload to use it.
 */
public class EventsScreen extends ForgeScreen {
    static final String[][] TRIGGERS = {
            {"player_login", "A player joins", ""},
            {"player_respawn", "A player respawns", ""},
            {"player_chat", "A player chats", ""},
            {"block_break", "A block is broken", "block"},
            {"block_place", "A block is placed", "block"},
            {"block_right_click", "A block is right-clicked", "block"},
            {"item_right_click", "An item is right-clicked", "item"},
            {"item_pickup", "An item is picked up", "item"},
            {"entity_death", "A mob is killed by a player", "entity"},
            {"entity_hurt", "A mob is hurt by a player", "entity"},
            {"command", "A player types a command", "text"},
            {"player_death", "A player dies", ""},
            {"timer", "Every so many seconds", "number"}};

    static final String[][] ACTIONS = {
            {"message", "Send the player a message"},
            {"give_item", "Give the player an item"},
            {"command", "Run a command"},
            {"cancel", "Cancel it"}};

    private static final int ROW = 22;
    private final JsonArray rules = new JsonArray();
    private boolean requested = false;
    private boolean loaded = false;
    private boolean unsaved = false;
    private int left;
    private int boxWidth;
    private int perPage = 1;
    private final int top = 54;

    public EventsScreen(Screen parent) {
        super(Component.literal("Events"), parent);
        this.status = "Loading...";
    }

    static String triggerLabel(String id) {
        for (String[] t : TRIGGERS) {
            if (t[0].equals(id)) {
                return t[1];
            }
        }
        return id;
    }

    static String describe(JsonObject r) {
        String trigger = r.has("trigger") ? r.get("trigger").getAsString() : "";
        String text = trigger.equals("timer")
                ? "Every " + (r.has("filter") ? r.get("filter").getAsString() : "?") + " seconds"
                : "When " + triggerLabel(trigger).toLowerCase();
        if (!trigger.equals("timer") && r.has("filter") && !r.get("filter").getAsString().isEmpty()) {
            text += " (" + Names.pretty(r.get("filter").getAsString()) + ")";
        }
        String action = r.has("action") ? r.get("action").getAsString() : "";
        for (String[] a : ACTIONS) {
            if (a[0].equals(action)) {
                text += "  ->  " + a[1].toLowerCase();
            }
        }
        return text;
    }

    @Override
    protected void forgeInit() {
        if (!requested) {
            requested = true;
            PacketDistributor.sendToServer(new RecipeEditPayload("KJS_EVENTS_GET", "all", ""));
        }
        boxWidth = Math.min(this.width - 20, 460);
        left = (this.width - boxWidth) / 2;
        perPage = Math.max(1, (this.height - top - 46) / ROW);
        forgetDynamic();
        enableSmoothList(left, top, left + boxWidth, top + perPage * ROW);
        buildList();

        int by = this.height - 28;
        this.addRenderableWidget(KButton.of(Component.literal("New rule"), b -> {
            JsonObject r = new JsonObject();
            r.addProperty("trigger", "player_login");
            r.addProperty("action", "message");
            r.addProperty("text", "Welcome, {player}!");
            rules.add(r);
            unsaved = true;
            this.minecraft.setScreen(new RuleScreen(this, r, () -> removeRule(r)));
        }).bounds(left, by, 80, 20).tooltip(Tooltip.create(Component.literal("Make a new rule."))).build());
        this.addRenderableWidget(KButton.of(Component.literal("Save"), b -> {
            PacketDistributor.sendToServer(new RecipeEditPayload("KJS_EVENTS_SET", "all", rules.toString()));
            status = "Saving...";
        }).bounds(left + 84, by, 70, 20).tooltip(Tooltip.create(Component.literal(
                "Write the rules as a KubeJS script. Then type /reload in the game."))).build());
        this.addRenderableWidget(KButton.of(Component.literal("Reload"), b -> {
            PacketDistributor.sendToServer(new RecipeEditPayload("KJS_RELOAD", "", ""));
            status = "Reloading...";
        }).bounds(left + 158, by, 70, 20).tooltip(Tooltip.create(Component.literal(
                "Same as typing /reload. Save first."))).build());
        this.addRenderableWidget(KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, by, 70, 20).build());
    }

    private void removeRule(JsonObject r) {
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i) == r) {
                rules.remove(i);
                break;
            }
        }
        unsaved = true;
    }

    @Override
    protected void rebuildList() {
        buildList();
    }

    private void buildList() {
        clearDynamic();
        scroll.set(rules.size(), perPage, ROW);
        for (int i = 0; i <= perPage; i++) {
            int index = scroll.first() + i;
            if (index >= rules.size()) {
                break;
            }
            final JsonObject r = rules.get(index).getAsJsonObject();
            addDynamic(new RowButton(left, top + i * ROW, boxWidth, ROW - 2, (index + 1) + ".  " + describe(r),
                    b -> {
                        unsaved = true;
                        this.minecraft.setScreen(new RuleScreen(this, r, () -> removeRule(r)));
                    }));
        }
    }

    @Override
    public void onData(String kind, String id, String data) {
        if (kind.equals("KJS_EVENTS") && !loaded) {
            try {
                rules.asList().clear();
                for (JsonElement e : JsonParser.parseString(data).getAsJsonArray()) {
                    rules.add(e);
                }
                loaded = true;
                status = "";
                this.rebuildWidgets();
            } catch (Exception e) {
                status = "Could not read the saved rules: " + e.getMessage();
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
        StationInfo.banner(g, this.font, this.width, new StationInfo.Info("Events", Items.REDSTONE_TORCH, 0xFFB5483F),
                "When something happens, do something");
        g.drawString(this.font, "Click a rule to change it. Save, then type /reload in the game.", left, 36, Theme.MUTED, false);
        if (loaded && rules.size() == 0) {
            g.drawCenteredString(this.font, "No rules yet. Press New rule to make one.", this.width / 2, 80, 0xAAAAAA);
        }
        drawStatus(g, left, this.height - 42, boxWidth - 90);
        if (unsaved) {
            g.drawString(this.font, "* not saved yet", left + boxWidth - 80, 36, 0xFF8888);
        }
    }
}
