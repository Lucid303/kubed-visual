package dev.kubedvisual;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Change the properties of one item or block, like stack size, burn time, hardness or light. The changes are saved
 * as a KubeJS startup script (kubejs/startup_scripts), so the game must be restarted to apply them.
 */
public class PropsScreen extends ForgeScreen {
    private enum Type { INT, FLOAT, BOOL, CHOICE }

    private record Prop(String key, String label, Type type, double min, double max, String tip, String... options) {}

    private static final List<Prop> ITEM_PROPS = List.of(
            new Prop("maxStackSize", "Stack size", Type.INT, 1, 99, "How many fit in one slot."),
            new Prop("maxDamage", "Durability", Type.INT, 0, 100000, "Uses before it breaks. 0 = it cannot be damaged."),
            new Prop("burnTime", "Fuel burn time", Type.INT, 0, 1000000, "Ticks in a furnace. 200 smelts one item. 0 = not a fuel."),
            new Prop("fireResistant", "Survives fire and lava", Type.BOOL, 0, 0, "Like netherite: the dropped item does not burn."),
            new Prop("rarity", "Name color (rarity)", Type.CHOICE, 0, 0, "White, yellow, aqua or pink name.", "common", "uncommon", "rare", "epic"),
            new Prop("hunger", "Food: hunger restored", Type.INT, 0, 20, "How many hunger points eating it gives. Setting this makes the item edible."),
            new Prop("saturation", "Food: saturation", Type.FLOAT, 0, 20, "How long the hunger stays away."),
            new Prop("alwaysEdible", "Food: eat when full", Type.BOOL, 0, 0, "Can be eaten even with a full hunger bar."),
            new Prop("fastToEat", "Food: eaten quickly", Type.BOOL, 0, 0, "Takes half the time to eat."),
            new Prop("removeFood", "Make it not edible", Type.BOOL, 0, 0, "Takes the food property away."));

    private static final List<Prop> BLOCK_PROPS = List.of(
            new Prop("destroySpeed", "Hardness (break time)", Type.FLOAT, -1, 100000, "How long it takes to break. -1 = cannot be broken."),
            new Prop("explosionResistance", "Blast resistance", Type.FLOAT, 0, 100000, "How well it survives explosions."),
            new Prop("lightEmission", "Light level", Type.INT, 0, 15, "How much light it gives off (0-15)."),
            new Prop("friction", "Slipperiness", Type.FLOAT, 0, 2, "0.6 is normal, higher is more slippery (ice is 0.98)."),
            new Prop("speedFactor", "Walking speed", Type.FLOAT, 0, 5, "1 is normal; soul sand is 0.4."),
            new Prop("jumpFactor", "Jump height", Type.FLOAT, 0, 5, "1 is normal; honey is 0.5."),
            new Prop("hasCollision", "You can walk into it", Type.BOOL, 0, 0, "Turn off to walk through it."),
            new Prop("requiredTool", "Needs the right tool to drop", Type.BOOL, 0, 0, "Without the right tool it drops nothing."));

    private static final int ROW = 24;
    private final boolean block;
    private final String target;
    private final List<Prop> props;
    private JsonObject values = null;
    private boolean requested = false;
    private int left;
    private int boxWidth;
    private int perPage = 1;
    private final int top = 54;

    public PropsScreen(Screen parent, boolean block, String target) {
        super(Component.literal(block ? "Blocks" : "Items"), parent);
        this.block = block;
        this.target = target;
        this.props = block ? BLOCK_PROPS : ITEM_PROPS;
        this.status = "Loading...";
    }

    private String kind() {
        return block ? "block" : "item";
    }

    // ------------------------------------------------------------ what the game does now

    private Item item() {
        ResourceLocation rl = ResourceLocation.tryParse(target);
        return rl == null ? Items.AIR : BuiltInRegistries.ITEM.get(rl);
    }

    private Block blockObj() {
        ResourceLocation rl = ResourceLocation.tryParse(target);
        return rl == null ? net.minecraft.world.level.block.Blocks.AIR : BuiltInRegistries.BLOCK.get(rl);
    }

    /** The value the game has right now, as a number (booleans are 0 or 1, rarity is its position). */
    private double defaultNumber(Prop p) {
        try {
            if (block) {
                Block b = blockObj();
                BlockState st = b.defaultBlockState();
                return switch (p.key()) {
                    case "destroySpeed" -> b.defaultDestroyTime();
                    case "explosionResistance" -> b.getExplosionResistance();
                    case "lightEmission" -> st.getLightEmission();
                    case "friction" -> b.getFriction();
                    case "speedFactor" -> b.getSpeedFactor();
                    case "jumpFactor" -> b.getJumpFactor();
                    case "hasCollision" -> 1;
                    case "requiredTool" -> st.requiresCorrectToolForDrops() ? 1 : 0;
                    default -> 0;
                };
            }
            ItemStack stack = new ItemStack(item());
            FoodProperties food = stack.get(DataComponents.FOOD);
            return switch (p.key()) {
                case "maxStackSize" -> stack.getMaxStackSize();
                case "maxDamage" -> stack.getMaxDamage();
                case "burnTime" -> stack.getBurnTime(null);
                case "fireResistant" -> stack.has(DataComponents.FIRE_RESISTANT) ? 1 : 0;
                case "rarity" -> stack.getRarity().ordinal();
                case "hunger" -> food == null ? 0 : food.nutrition();
                case "saturation" -> food == null ? 0 : food.saturation();
                case "alwaysEdible" -> food != null && food.canAlwaysEat() ? 1 : 0;
                case "fastToEat" -> food != null && food.eatSeconds() <= 0.8f ? 1 : 0;
                default -> 0;
            };
        } catch (Exception e) {
            return 0;
        }
    }

    private static String fmt(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(Math.round(v * 1000.0) / 1000.0);
    }

    // ------------------------------------------------------------ screen

    @Override
    protected void forgeInit() {
        if (!requested) {
            requested = true;
            PacketDistributor.sendToServer(new RecipeEditPayload("KJS_PROPS_GET", kind() + "|" + target, ""));
        }
        boxWidth = Math.min(this.width - 20, 420);
        left = (this.width - boxWidth) / 2;
        perPage = Math.max(1, (this.height - top - 56) / ROW);
        forgetDynamic();
        enableSmoothList(left, top, left + boxWidth, top + perPage * ROW);
        buildRowWidgets();

        int by = this.height - 28;
        this.addRenderableWidget(KButton.of(Component.literal("Save"), b -> {
            PacketDistributor.sendToServer(new RecipeEditPayload("KJS_PROPS_SET", kind() + "|" + target,
                    values == null ? "{}" : values.toString()));
            status = "Saving...";
        }).bounds(left, by, 70, 20).tooltip(Tooltip.create(Component.literal(
                "Write your changes as a KubeJS startup script. Restart the game to apply."))).build());
        this.addRenderableWidget(KButton.of(Component.literal("Reset all"), b -> {
            values = new JsonObject();
            PacketDistributor.sendToServer(new RecipeEditPayload("KJS_PROPS_SET", kind() + "|" + target, "{}"));
            status = "Putting everything back to normal...";
            this.rebuildWidgets();
        }).bounds(left + 74, by, 70, 20).tooltip(Tooltip.create(Component.literal(
                "Forget every change to this " + kind() + "."))).build());
        this.addRenderableWidget(KButton.of(Component.literal("Back"), b -> this.onClose())
                .bounds(this.width - 78, by, 70, 20).build());
    }

    @Override
    protected void rebuildList() {
        buildRowWidgets();
    }

    private void buildRowWidgets() {
        clearDynamic();
        scroll.set(props.size(), perPage, ROW);
        if (values == null) {
            return;
        }
        startRows();
        for (int i = 0; i <= perPage; i++) {
            int index = scroll.first() + i;
            if (index >= props.size()) {
                break;
            }
            addControl(props.get(index), top + i * ROW);
        }
        endRows();
    }

    private void addControl(Prop p, int y) {
        double def = defaultNumber(p);
        int x = left + 250;
        switch (p.type()) {
            case INT, FLOAT -> {
                String shown = values.has(p.key()) ? values.get(p.key()).getAsString() : fmt(def);
                numberBox(x, y + 3, 70, shown, p.type() == Type.FLOAT, p.min() < 0, v -> {
                    double clamped = Math.max(p.min(), Math.min(p.max(), v));
                    if (Math.abs(clamped - def) < 1.0e-9) {
                        values.remove(p.key());
                    } else if (p.type() == Type.INT) {
                        values.addProperty(p.key(), (long) clamped);
                    } else {
                        values.addProperty(p.key(), clamped);
                    }
                });
                this.addRenderableWidget(KButton.of(Component.literal("Reset"), b -> {
                    values.remove(p.key());
                    this.rebuildWidgets();
                }).bounds(x + 74, y + 3, 44, 16).tooltip(Tooltip.create(Component.literal("Back to the normal value."))).build());
            }
            case BOOL -> {
                boolean defBool = def > 0.5;
                Supplier<String> label = () -> values.has(p.key())
                        ? (values.get(p.key()).getAsBoolean() ? "On" : "Off")
                        : "Normal (" + (defBool ? "on" : "off") + ")";
                this.addRenderableWidget(KButton.of(Component.literal(label.get()), b -> {
                    if (values.has(p.key())) {
                        values.remove(p.key());
                    } else {
                        values.addProperty(p.key(), !defBool);
                    }
                    b.setMessage(Component.literal(label.get()));
                }).bounds(x, y + 3, 118, 16).tooltip(Tooltip.create(Component.literal(p.tip()))).build());
            }
            case CHOICE -> {
                String defChoice = p.options()[(int) Math.max(0, Math.min(p.options().length - 1, def))];
                Supplier<String> label = () -> values.has(p.key())
                        ? values.get(p.key()).getAsString() : defChoice + " (normal)";
                this.addRenderableWidget(KButton.of(Component.literal(label.get()), b -> {
                    String now = values.has(p.key()) ? values.get(p.key()).getAsString() : defChoice;
                    int at = 0;
                    for (int k = 0; k < p.options().length; k++) {
                        if (p.options()[k].equals(now)) {
                            at = k;
                        }
                    }
                    String next = p.options()[(at + 1) % p.options().length];
                    if (next.equals(defChoice)) {
                        values.remove(p.key());
                    } else {
                        values.addProperty(p.key(), next);
                    }
                    b.setMessage(Component.literal(label.get()));
                }).bounds(x, y + 3, 118, 16).tooltip(Tooltip.create(Component.literal(p.tip()))).build());
            }
        }
    }

    @Override
    public void onData(String kind, String id, String data) {
        if (kind.equals("KJS_PROPS") && id.equals(kind() + "|" + target)) {
            try {
                values = JsonParser.parseString(data).getAsJsonObject();
                status = "";
                this.rebuildWidgets();
            } catch (Exception e) {
                status = "Could not read the saved changes: " + e.getMessage();
            }
        }
    }

    @Override
    public void onServerResult(boolean ok, String message) {
        status = message;
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, new StationInfo.Info(block ? "Blocks" : "Items",
                block ? Items.STONE : Items.IRON_INGOT, block ? 0xFF6B6B6B : 0xFF3F6FB5), Names.pretty(target));
        g.drawString(this.font, "Changes need a game restart. Anything left on 'normal' is not touched.", left, 30, Theme.MUTED, false);
        g.drawString(this.font, "Values you type are checked against what the game uses now.", left, 41, Theme.MUTED, false);
        if (values != null) {
            int off = scroll.pixelOffset();
            Ui.scissor(g, left, top, left + boxWidth, top + perPage * ROW);
            for (int i = 0; i <= perPage; i++) {
                int index = scroll.first() + i;
                if (index >= props.size()) {
                    break;
                }
                int y = top + i * ROW - off;
                Prop p = props.get(index);
                Ui.scrollText(g, this.font, p.label(), left + 4, y + 7, 236, values.has(p.key()) ? 0xFFFFFF55 : 0xFFFFFFFF,
                        Ui.inside(mouseX, mouseY, left + 4, y, 236, ROW) && mouseY >= top && mouseY < top + perPage * ROW);
            }
            Ui.scissorOff(g);
        }
        drawStatus(g, left, this.height - 42, boxWidth);
    }
}
