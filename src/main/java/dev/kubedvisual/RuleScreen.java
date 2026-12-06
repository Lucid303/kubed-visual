package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonObject;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;

/** Edits one rule of the Events forge: what happens, what it applies to, and what to do. */
public class RuleScreen extends ForgeScreen {
    private final JsonObject rule;
    private final Runnable onDelete;
    private EditBox textBox;
    private int x;
    private int w;

    public RuleScreen(Screen parent, JsonObject rule, Runnable onDelete) {
        super(Component.literal("Rule"), parent);
        this.rule = rule;
        this.onDelete = onDelete;
    }

    private String get(String key) {
        return rule.has(key) && rule.get(key).isJsonPrimitive() ? rule.get(key).getAsString() : "";
    }

    private String filterKind() {
        for (String[] t : EventsScreen.TRIGGERS) {
            if (t[0].equals(get("trigger"))) {
                return t[2];
            }
        }
        return "";
    }

    private boolean canCancel() {
        return get("trigger").startsWith("entity_");
    }

    private static int indexOf(String[][] list, String id) {
        for (int i = 0; i < list.length; i++) {
            if (list[i][0].equals(id)) {
                return i;
            }
        }
        return 0;
    }

    @Override
    protected void forgeInit() {
        w = Math.min(this.width - 20, 380);
        x = (this.width - w) / 2;
        int y = 54;

        // 1. trigger
        this.addRenderableWidget(KButton.of(Component.literal("When: " + EventsScreen.triggerLabel(get("trigger"))), b -> {
            int at = (indexOf(EventsScreen.TRIGGERS, get("trigger")) + 1) % EventsScreen.TRIGGERS.length;
            rule.addProperty("trigger", EventsScreen.TRIGGERS[at][0]);
            rule.remove("filter");
            if (get("action").equals("cancel") && !canCancel()) {
                rule.addProperty("action", "message");
            }
            this.rebuildWidgets();
        }).bounds(x, y, w, 18).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                "Click to switch to the next trigger."))).build());
        y += 24;

        // 2. what it applies to
        String kind = filterKind();
        if (kind.equals("number")) {
            EditBox secondsBox = numberBox(x, y, 90, get("filter").isEmpty() ? "60" : get("filter"), false, false,
                    v -> rule.addProperty("filter", String.valueOf((int) Math.max(1, Math.min(86400, v)))));
            secondsBox.setHint(Component.literal("Seconds"));
            if (get("filter").isEmpty()) {
                rule.addProperty("filter", "60");
            }
            y += 24;
        } else if (kind.equals("text")) {
            EditBox nameBox = new KEditBox(this.font, x, y, w, 18, Component.literal("Command"));
            nameBox.setMaxLength(30);
            nameBox.setHint(Component.literal("Command name without the /, like home"));
            nameBox.setValue(get("filter"));
            nameBox.setResponder(t -> rule.addProperty("filter", t.toLowerCase().replaceAll("[^a-z0-9_]", "")));
            this.addRenderableWidget(nameBox);
            y += 24;
        } else if (!kind.isEmpty()) {
            String shown = get("filter").isEmpty() ? "anything" : Names.pretty(get("filter"));
            this.addRenderableWidget(KButton.of(Component.literal("Only for: " + shown), b -> chooseFilter(kind))
                    .bounds(x, y, w - 60, 18).build());
            this.addRenderableWidget(KButton.of(Component.literal("Any"), b -> {
                rule.remove("filter");
                this.rebuildWidgets();
            }).bounds(x + w - 56, y, 56, 18).build());
            y += 24;
        }

        // 3. action
        this.addRenderableWidget(KButton.of(Component.literal("Do: " + actionLabel(get("action"))), b -> {
            List<String> options = new ArrayList<>();
            for (String[] a : EventsScreen.ACTIONS) {
                if (!a[0].equals("cancel") || canCancel()) {
                    options.add(a[0]);
                }
            }
            int at = options.indexOf(get("action"));
            rule.addProperty("action", options.get((at + 1) % options.size()));
            this.rebuildWidgets();
        }).bounds(x, y, w, 18).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                "Click to switch to the next action."))).build());
        y += 24;

        // 4. details of the action
        String action = get("action");
        if (action.equals("message") || action.equals("command")) {
            textBox = new KEditBox(this.font, x, y, w, 18, Component.literal("Text"));
            textBox.setMaxLength(200);
            textBox.setHint(Component.literal(action.equals("message")
                    ? "Message ({player} = the player's name)" : "Command, without the /  ({player} = the player)"));
            textBox.setValue(get("text"));
            textBox.setResponder(t -> rule.addProperty("text", t));
            this.addRenderableWidget(textBox);
            y += 24;
        } else if (action.equals("give_item")) {
            String shown = get("item").isEmpty() ? "pick an item" : Names.pretty(get("item"));
            this.addRenderableWidget(KButton.of(Component.literal("Item: " + shown), b ->
                    this.minecraft.setScreen(new ItemPickerScreen(this, "Item to give", false, id -> {
                        rule.addProperty("item", id);
                        this.minecraft.tell(this::rebuildWidgets);
                    }))).bounds(x, y, w - 90, 18).build());
            numberBox(x + w - 84, y + 1, 40, rule.has("count") ? get("count") : "1", false, false,
                    v -> rule.addProperty("count", (int) Math.max(1, Math.min(64, v))));
            y += 24;
        }

        this.addRenderableWidget(KButton.of(Component.literal("Delete rule"), b -> {
            onDelete.run();
            this.onClose();
        }).bounds(x, this.height - 28, 90, 20).build());
        this.addRenderableWidget(KButton.of(Component.literal("Done"), b -> this.onClose())
                .bounds(this.width - 78, this.height - 28, 70, 20).build());
    }

    private static String actionLabel(String id) {
        for (String[] a : EventsScreen.ACTIONS) {
            if (a[0].equals(id)) {
                return a[1];
            }
        }
        return id;
    }

    private void chooseFilter(String kind) {
        switch (kind) {
            case "block" -> this.minecraft.setScreen(new ItemPickerScreen(this, "Which block", true, id -> {
                rule.addProperty("filter", id);
                this.minecraft.tell(this::rebuildWidgets);
            }));
            case "text", "number" -> { }
            case "item" -> this.minecraft.setScreen(new ItemPickerScreen(this, "Which item", false, id -> {
                rule.addProperty("filter", id);
                this.minecraft.tell(this::rebuildWidgets);
            }));
            default -> {
                List<String> ids = new ArrayList<>();
                BuiltInRegistries.ENTITY_TYPE.stream().filter(EntityType::canSummon)
                        .forEach(t -> ids.add(BuiltInRegistries.ENTITY_TYPE.getKey(t).toString()));
                ids.sort(String::compareTo);
                this.minecraft.setScreen(new IdPickerScreen(this, "Which mob", ids, id -> {
                    rule.addProperty("filter", id);
                    this.minecraft.tell(this::rebuildWidgets);
                }, id -> Names.display("entity", id)));
            }
        }
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, new StationInfo.Info("Events",
                net.minecraft.world.item.Items.REDSTONE_TORCH, 0xFFB5483F), "Edit a rule");
        g.drawString(this.font, EventsScreen.describe(rule), x, 36, Theme.MUTED, false);
    }
}
