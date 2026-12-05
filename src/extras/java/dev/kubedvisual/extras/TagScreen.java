package dev.kubedvisual.extras;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import dev.kubedvisual.ClientState;
import dev.kubedvisual.ForgeScreen;
import dev.kubedvisual.IdPickerScreen;
import dev.kubedvisual.ItemPickerScreen;
import dev.kubedvisual.RecipeEditPayload;
import dev.kubedvisual.StationInfo;
import dev.kubedvisual.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.PacketDistributor;

/** The members of one tag, shown as icons. Click a member to take it out, press Add to put something in. */
public class TagScreen extends ForgeScreen {
    private static final int CELL = 20;

    private final String registry;
    private final String tagId;
    private final List<String> current = new ArrayList<>();
    private final Set<String> added = new LinkedHashSet<>();
    private final Set<String> removed = new LinkedHashSet<>();
    private final List<String> shown = new ArrayList<>();
    private int cols = 1;
    private int rows = 1;
    private int gx;
    private final int gy = 52;
    private int seenVersion = -1;

    public TagScreen(Screen parent, String registry, String tagId) {
        super(Component.literal("Tag"), parent);
        this.registry = registry;
        this.tagId = tagId;
    }

    private static <T> List<String> membersOf(Registry<T> reg, ResourceLocation tag) {
        List<String> out = new ArrayList<>();
        reg.getTag(TagKey.create(reg.key(), tag)).ifPresent(named -> named.forEach(holder ->
                holder.unwrapKey().ifPresent(key -> out.add(key.location().toString()))));
        out.sort(String::compareTo);
        return out;
    }

    private void loadMembers() {
        current.clear();
        ResourceLocation tag = ResourceLocation.tryParse(tagId);
        if (tag != null) {
            switch (registry) {
                case "block" -> current.addAll(membersOf(BuiltInRegistries.BLOCK, tag));
                case "entity_type" -> current.addAll(membersOf(BuiltInRegistries.ENTITY_TYPE, tag));
                default -> current.addAll(membersOf(BuiltInRegistries.ITEM, tag));
            }
        }
        seenVersion = ClientState.recipeVersion;
        shown.clear();
        shown.addAll(current);
        for (String a : added) {
            if (!shown.contains(a)) {
                shown.add(a);
            }
        }
    }

    static ItemStack iconOf(String registry, String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            return ItemStack.EMPTY;
        }
        if (registry.equals("block")) {
            Block block = BuiltInRegistries.BLOCK.getOptional(rl).orElse(null);
            return block == null || block.asItem() == Items.AIR ? ItemStack.EMPTY : new ItemStack(block.asItem());
        }
        if (registry.equals("enchantment")) {
            return new ItemStack(Items.ENCHANTED_BOOK);
        }
        if (registry.equals("entity_type")) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null);
            SpawnEggItem egg = type == null ? null : SpawnEggItem.byId(type);
            return egg == null ? new ItemStack(Items.BONE) : new ItemStack(egg);
        }
        return BuiltInRegistries.ITEM.getOptional(rl).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    @Override
    protected void forgeInit() {
        loadMembers();
        cols = Math.max(1, Math.min(22, (this.width - 20) / CELL));
        rows = Math.max(1, (this.height - gy - 40) / CELL);
        gx = (this.width - cols * CELL) / 2;
        enableSmoothList(gx, gy, gx + cols * CELL, gy + rows * CELL);
        scroll.set((shown.size() + cols - 1) / cols, rows, CELL);

        int by = this.height - 28;
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Add"), b -> addMember())
                .bounds(gx, by, 56, 20).tooltip(Tooltip.create(Component.literal("Put another one into this tag."))).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Apply"), b -> apply())
                .bounds(gx + 60, by, 56, 20).tooltip(Tooltip.create(Component.literal("Save your changes to the game."))).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Restore"), b -> {
            PacketDistributor.sendToServer(new RecipeEditPayload("TAG_RESTORE", registry + "|" + tagId, ""));
            added.clear();
            removed.clear();
        }).bounds(gx + 120, by, 56, 20).tooltip(Tooltip.create(Component.literal("Put the original tag back."))).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, by, 70, 20).build());
    }

    private void addMember() {
        if (registry.equals("entity_type")) {
            List<String> ids = new ArrayList<>();
            BuiltInRegistries.ENTITY_TYPE.keySet().forEach(k -> ids.add(k.toString()));
            ids.sort(String::compareTo);
            this.minecraft.setScreen(new IdPickerScreen(this, "Add a mob", ids, id -> {
                added.add(id);
                removed.remove(id);
            }, id -> dev.kubedvisual.Names.display("entity", id)));
        } else {
            this.minecraft.setScreen(new ItemPickerScreen(this, "Add to the tag", registry.equals("block"), id -> {
                added.add(id);
                removed.remove(id);
            }));
        }
    }

    private void apply() {
        JsonArray add = new JsonArray();
        added.stream().filter(a -> !current.contains(a)).forEach(add::add);
        JsonArray remove = new JsonArray();
        removed.stream().filter(current::contains).forEach(remove::add);
        if (add.isEmpty() && remove.isEmpty()) {
            status = "Nothing changed yet.";
            return;
        }
        JsonObject o = new JsonObject();
        o.add("add", add);
        o.add("remove", remove);
        PacketDistributor.sendToServer(new RecipeEditPayload("TAG_EDIT", registry + "|" + tagId, o.toString()));
        status = "Saving...";
    }

    @Override
    protected void onForgeTick() {
        if (seenVersion != ClientState.recipeVersion) {
            loadMembers();
        }
    }

    @Override
    public void onServerResult(boolean ok, String message) {
        status = message;
        if (ok) {
            added.clear();
            removed.clear();
        }
    }

    @Override
    public boolean forgeMouseClicked(double mouseX, double mouseY, int button) {
        if (super.forgeMouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (mouseY < gy || mouseY >= gy + rows * CELL) {
            return false;
        }
        int firstRow = scroll.first();
        int off = scroll.pixelOffset();
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c < cols; c++) {
                int index = (firstRow + r) * cols + c;
                if (index >= shown.size()) {
                    break;
                }
                if (Ui.inside(mouseX, mouseY, gx + c * CELL, gy + r * CELL - off, CELL - 2, CELL - 2)) {
                    String id = shown.get(index);
                    if (added.contains(id)) {
                        added.remove(id);
                        loadMembers();
                    } else if (!removed.remove(id)) {
                        removed.add(id);
                    }
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, TagForgeScreen.INFO, "#" + tagId);
        g.drawString(this.font, "Click an icon to take it out of the tag (red). Green = newly added.", gx, 28, 0x888888);
        g.drawString(this.font, shown.size() + " in this tag", gx, 40, 0xAAAAAA);

        Component hover = null;
        scroll.set((shown.size() + cols - 1) / cols, rows, CELL);
        int firstRow = scroll.first();
        int off = scroll.pixelOffset();
        Ui.scissor(g, gx, gy, gx + cols * CELL, gy + rows * CELL);
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c < cols; c++) {
                int index = (firstRow + r) * cols + c;
                if (index >= shown.size()) {
                    break;
                }
                String id = shown.get(index);
                int x = gx + c * CELL;
                int y = gy + r * CELL - off;
                Ui.slot(g, x, y, CELL - 2);
                ItemStack icon = iconOf(registry, id);
                if (!icon.isEmpty()) {
                    g.renderItem(icon, x + 1, y + 1);
                }
                if (removed.contains(id)) {
                    g.fill(x + 1, y + 1, x + CELL - 3, y + CELL - 3, 0x80FF0000);
                } else if (added.contains(id)) {
                    Ui.outline(g, x, y, CELL - 2, CELL - 2, 0xFF55FF55);
                }
                if (mouseY >= gy && mouseY < gy + rows * CELL && Ui.inside(mouseX, mouseY, x, y, CELL - 2, CELL - 2)) {
                    hover = Component.literal(id);
                }
            }
        }
        Ui.scissorOff(g);
        drawStatus(g, gx, this.height - 52, this.width - 2 * gx);
        if (hover != null) {
            g.renderTooltip(this.font, hover, mouseX, mouseY);
        }
    }
}
