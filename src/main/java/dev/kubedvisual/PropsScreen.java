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
    private enum Type { INT, FLOAT, BOOL, CHOICE, TEXT, ITEMPICK, BLOCKPICK, ENTITYPICK }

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

    private static final List<Prop> TEXT_PROPS = List.of(
            new Prop("name", "New name", Type.TEXT, 0, 0, "Leave empty to keep the normal name."),
            new Prop("tip1", "Tooltip line 1", Type.TEXT, 0, 0, "Shown under the name when you hover the item."),
            new Prop("tip2", "Tooltip line 2", Type.TEXT, 0, 0, "A second line."),
            new Prop("tip3", "Tooltip line 3", Type.TEXT, 0, 0, "A third line."));

    private static final List<Prop> NEW_ITEM_PROPS = List.of(
            new Prop("displayName", "Name", Type.TEXT, 0, 0, "What the item is called in the game."),
            new Prop("type", "Kind of item", Type.CHOICE, 0, 0, "A plain item, a tool or a piece of armor.",
                    "basic", "sword", "pickaxe", "axe", "shovel", "hoe", "shears", "helmet", "chestplate", "leggings", "boots"),
            new Prop("tier", "Material (tools and armor)", Type.CHOICE, 0, 0,
                    "How strong it is. For armor, wood = leather and stone = chainmail.",
                    "wood", "stone", "iron", "gold", "diamond", "netherite"),
            new Prop("attackDamageBonus", "Tools: extra attack damage", Type.FLOAT, -20, 1000,
                    "Added to the damage of a sword, axe and so on. 0 = what the material gives."),
            new Prop("toolSpeed", "Tools: mining speed", Type.FLOAT, 0, 1000,
                    "How fast it mines. 0 = what the material gives (iron is 6)."),
            new Prop("texture", "Looks like", Type.ITEMPICK, 0, 0,
                    "Borrow the picture of an existing item. Pick 'own png' to use kubejs/assets/kubejs/textures/item/<name>.png."),
            new Prop("maxStackSize", "Stack size", Type.INT, 1, 99, "How many fit in one slot."),
            new Prop("rarity", "Name color (rarity)", Type.CHOICE, 0, 0, "White, yellow, aqua or pink name.", "common", "uncommon", "rare", "epic"),
            new Prop("glow", "Enchantment glow", Type.BOOL, 0, 0, "Shiny like an enchanted item."),
            new Prop("burnTime", "Fuel burn time", Type.INT, 0, 1000000, "Ticks in a furnace. 200 smelts one item. 0 = not a fuel."),
            new Prop("hunger", "Food: hunger restored", Type.INT, 0, 20, "More than 0 makes it edible."),
            new Prop("saturation", "Food: saturation", Type.FLOAT, 0, 20, "How long the hunger stays away."));

    private static final List<Prop> NEW_BLOCK_PROPS = List.of(
            new Prop("displayName", "Name", Type.TEXT, 0, 0, "What the block is called in the game."),
            new Prop("texture", "Looks like", Type.BLOCKPICK, 0, 0, "Borrow the look of an existing block."),
            new Prop("hardness", "Hardness (break time)", Type.FLOAT, 0, 100000, "How long it takes to break. Stone is 1.5."),
            new Prop("resistance", "Blast resistance", Type.FLOAT, 0, 100000, "How well it survives explosions. Stone is 6."),
            new Prop("requiresTool", "Needs the right tool to drop", Type.BOOL, 0, 0, "Without the right tool it drops nothing."));

    private static final List<Prop> NEW_FLUID_PROPS = List.of(
            new Prop("displayName", "Name", Type.TEXT, 0, 0, "What the fluid is called in the game."),
            new Prop("style", "Look", Type.CHOICE, 0, 0, "Thick like lava, or thin like water.", "thick", "thin"),
            new Prop("color", "Color (6 hex digits)", Type.TEXT, 0, 0, "For example FF0000 is red, 3F76E4 is water blue."),
            new Prop("bucket", "Has a bucket", Type.BOOL, 0, 0, "Turn off for a fluid with no bucket item."),
            new Prop("placeable", "Can be placed in the world", Type.BOOL, 0, 0, "Turn off for a fluid that only exists in machines."));

    private static final List<Prop> NEW_ADV_PROPS = List.of(
            new Prop("title", "Title", Type.TEXT, 0, 0, "The name shown in the advancement screen and the pop-up."),
            new Prop("description", "Description", Type.TEXT, 0, 0, "The line under the title."),
            new Prop("icon", "Icon", Type.ITEMPICK, 0, 0, "The item drawn in the pop-up."),
            new Prop("frame", "Shape of the frame", Type.CHOICE, 0, 0, "Task is square, goal is round, challenge is spiky.",
                    "task", "goal", "challenge"),
            new Prop("trigger", "How you get it", Type.CHOICE, 0, 0, "Have an item in your inventory, or kill a mob.", "item", "kill"),
            new Prop("item", "Item needed (obtain)", Type.ITEMPICK, 0, 0, "Used when 'How you get it' is item."),
            new Prop("mob", "Mob to kill", Type.ENTITYPICK, 0, 0, "Used when 'How you get it' is kill."),
            new Prop("experience", "Experience reward", Type.INT, 0, 10000, "Experience points given."),
            new Prop("toast", "Show the pop-up", Type.BOOL, 0, 0, "The little box in the corner."),
            new Prop("announce", "Tell everyone in chat", Type.BOOL, 0, 0, "A chat message to all players."));

    private static final List<Prop> MOB_PROPS = List.of(
            new Prop("maxHealth", "Health", Type.FLOAT, 1, 10000, "Hit points. 2 points = 1 heart."),
            new Prop("attackDamage", "Attack damage", Type.FLOAT, 0, 10000, "Damage per hit (mobs that attack only)."),
            new Prop("speed", "Walking speed", Type.FLOAT, 0, 10, "Zombie 0.23, spider 0.3, player 0.1."),
            new Prop("armor", "Armor", Type.FLOAT, 0, 30, "Damage reduction, up to 30."),
            new Prop("followRange", "Notice range (blocks)", Type.FLOAT, 1, 128, "How far it notices targets."),
            new Prop("knockbackResistance", "Knockback resistance", Type.FLOAT, 0, 1, "0 = pushed normally, 1 = never pushed."));

    private static final int ROW = 24;
    private final String kind;
    private final boolean block;
    private final String target;
    private final List<Prop> props;
    private JsonObject values = null;
    private boolean requested = false;
    private int left;
    private int boxWidth;
    private int perPage = 1;
    private final int top = 54;

    /** kind is item, block, text (name and tooltip), newitem, newblock or newfluid. */
    public PropsScreen(Screen parent, String kind, String target) {
        super(Component.literal("Properties"), parent);
        this.kind = kind;
        this.block = kind.equals("block");
        this.target = target;
        this.props = switch (kind) {
            case "block" -> BLOCK_PROPS;
            case "text" -> TEXT_PROPS;
            case "newitem" -> NEW_ITEM_PROPS;
            case "newblock" -> NEW_BLOCK_PROPS;
            case "newfluid" -> NEW_FLUID_PROPS;
            case "newadv" -> NEW_ADV_PROPS;
            case "mob" -> MOB_PROPS;
            default -> ITEM_PROPS;
        };
        this.status = "Loading...";
    }

    private String kind() {
        return kind;
    }

    private boolean isNew() {
        return kind.startsWith("new");
    }

    /** The text value the game uses now (names, pictures, colors). */
    private String defaultText(Prop p) {
        if (kind.equals("text")) {
            if (p.key().equals("name")) {
                try {
                    return block ? blockObj().getName().getString() : item().getDescription().getString();
                } catch (Exception e) {
                    return "";
                }
            }
            return "";
        }
        return switch (p.key()) {
            case "displayName", "title" -> Names.pretty("x:" + target);
            case "texture" -> kind.equals("newblock") ? "minecraft:stone" : "minecraft:stick";
            case "icon", "item" -> "minecraft:diamond";
            case "mob" -> "minecraft:zombie";
            case "color" -> "FF0000";
            default -> "";
        };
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
            if (isNew()) {
                return switch (p.key()) {
                    case "maxStackSize" -> 64;
                    case "hardness" -> 1.5;
                    case "resistance" -> 6;
                    case "bucket", "placeable", "toast", "announce" -> 1;
                    case "tier" -> 2;
                    default -> 0;
                };
            }
            if (kind.equals("text")) {
                return 0;
            }
            if (kind.equals("mob")) {
                ResourceLocation rl = ResourceLocation.tryParse(target);
                net.minecraft.world.entity.EntityType<?> type = rl == null ? null : BuiltInRegistries.ENTITY_TYPE.get(rl);
                if (type == null || !net.minecraft.world.entity.ai.attributes.DefaultAttributes.hasSupplier(type)) {
                    return 0;
                }
                @SuppressWarnings("unchecked")
                var supplier = net.minecraft.world.entity.ai.attributes.DefaultAttributes
                        .getSupplier((net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.LivingEntity>) type);
                net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr = switch (p.key()) {
                    case "maxHealth" -> net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH;
                    case "attackDamage" -> net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE;
                    case "speed" -> net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED;
                    case "armor" -> net.minecraft.world.entity.ai.attributes.Attributes.ARMOR;
                    case "followRange" -> net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE;
                    default -> net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE;
                };
                return supplier.hasAttribute(attr) ? supplier.getBaseValue(attr) : 0;
            }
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
                (isNew() ? "Delete this creation." : "Forget every change here.")))).build());
        if (kind.equals("mob") || kind.equals("newadv")) {
            this.addRenderableWidget(KButton.of(Component.literal("Reload"), b -> {
                PacketDistributor.sendToServer(new RecipeEditPayload("KJS_RELOAD", "", ""));
                status = "Reloading...";
            }).bounds(left + 148, by, 70, 20).tooltip(Tooltip.create(Component.literal(
                    "Same as typing /reload. Save first."))).build());
        }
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
            case TEXT -> {
                String defText = defaultText(p);
                KEditBox box = new KEditBox(this.font, x, y + 3, Math.max(60, boxWidth - 256), 16, Component.literal(p.label()));
                box.setMaxLength(120);
                box.setValue(values.has(p.key()) ? values.get(p.key()).getAsString() : defText);
                box.setResponder(t -> {
                    if (t.isEmpty() || t.equals(defText)) {
                        values.remove(p.key());
                    } else {
                        values.addProperty(p.key(), t);
                    }
                });
                this.addRenderableWidget(box);
            }
            case ENTITYPICK -> {
                String defMob = defaultText(p);
                String nowMob = values.has(p.key()) ? values.get(p.key()).getAsString() : defMob;
                this.addRenderableWidget(KButton.of(Component.literal(Names.display("entity", nowMob)), b -> {
                    List<String> ids = new ArrayList<>();
                    BuiltInRegistries.ENTITY_TYPE.stream().filter(net.minecraft.world.entity.EntityType::canSummon)
                            .forEach(t -> ids.add(BuiltInRegistries.ENTITY_TYPE.getKey(t).toString()));
                    ids.sort(String::compareTo);
                    this.minecraft.setScreen(new IdPickerScreen(this, "Which mob", ids, id -> {
                        if (id.equals(defMob)) {
                            values.remove(p.key());
                        } else {
                            values.addProperty(p.key(), id);
                        }
                        this.minecraft.tell(this::rebuildWidgets);
                    }, id -> Names.display("entity", id)));
                }).bounds(x, y + 3, Math.max(60, boxWidth - 256), 16).tooltip(Tooltip.create(Component.literal(p.tip()))).build());
            }
            case ITEMPICK, BLOCKPICK -> {
                boolean blocks = p.type() == Type.BLOCKPICK;
                String defPick = defaultText(p);
                String now = values.has(p.key()) ? values.get(p.key()).getAsString() : defPick;
                this.addRenderableWidget(KButton.of(Component.literal(now.equals("own") ? "my own png" : Names.pretty(now)), b ->
                        this.minecraft.setScreen(new ItemPickerScreen(this, "Look like...", blocks, id -> {
                            if (id.equals(defPick)) {
                                values.remove(p.key());
                            } else {
                                values.addProperty(p.key(), id);
                            }
                            this.minecraft.tell(this::rebuildWidgets);
                        }))).bounds(x, y + 3, Math.max(60, boxWidth - 330), 16)
                        .tooltip(Tooltip.create(Component.literal(p.tip()))).build());
                if (!blocks && p.key().equals("texture")) {
                    this.addRenderableWidget(KButton.of(Component.literal("Own png"), b -> {
                        values.addProperty(p.key(), "own");
                        this.rebuildWidgets();
                    }).bounds(x + Math.max(60, boxWidth - 330) + 4, y + 3, 56, 16).build());
                }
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
        String title = switch (kind) {
            case "block" -> "Blocks";
            case "text" -> "Name and tooltip";
            case "newitem" -> "New item";
            case "newblock" -> "New block";
            case "newfluid" -> "New fluid";
            case "newadv" -> "New advancement";
            case "mob" -> "Mob stats";
            default -> "Items";
        };
        net.minecraft.world.item.Item icon = switch (kind) {
            case "block", "newblock" -> Items.STONE;
            case "newfluid" -> Items.WATER_BUCKET;
            case "newadv" -> Items.GOLDEN_APPLE;
            case "mob" -> Items.ZOMBIE_HEAD;
            case "text" -> Items.NAME_TAG;
            default -> Items.IRON_INGOT;
        };
        StationInfo.banner(g, this.font, this.width, new StationInfo.Info(title, icon,
                block ? 0xFF6B6B6B : 0xFF3F6FB5), isNew() ? (kind.equals("newadv") ? "kubedvisual:" : "kubejs:") + target
                : kind.equals("mob") ? Names.display("entity", target) : Names.pretty(target));
        String note = kind.equals("text") ? "Names show after F3+T, tooltips after F3+T (client scripts)."
                : kind.equals("newadv") ? "Type /reload in the game to get the advancement."
                : kind.equals("mob") ? "Applies to mobs that spawn after a /reload. Mobs already around keep their stats."
                : "Changes need a game restart. Anything left on 'normal' is not touched.";
        g.drawString(this.font, note, left, 30, Theme.MUTED, false);
        g.drawString(this.font, isNew() ? "Saving makes it exist; the id cannot change later." : "Yellow = changed from normal.", left, 41, Theme.MUTED, false);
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
