package dev.kubedvisual;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Server side of the forges that write KubeJS scripts: Items, Blocks and Events. The settings are kept in
 * config/kubedvisual/kubejs and the scripts are (re)written into the kubejs folder every time something is saved.
 * Also answers "where does this mob spawn" for the Mobs forge.
 */
public final class KubeJsData {
    private KubeJsData() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String HEADER = "// Written by Kubed Visual. Change things in the game; saving again rewrites this file.\n";

    public static boolean handle(String action, ServerPlayer player, MinecraftServer server, String id, String data) {
        try {
            switch (action) {
                case "KJS_PROPS_GET" -> propsGet(player, id);
                case "KJS_PROPS_SET" -> propsSet(player, id, data);
                case "KJS_PROPS_LIST" -> propsList(player, id);
                case "KJS_EVENTS_GET" -> eventsGet(player);
                case "KJS_HIDDEN_GET" -> hiddenGet(player);
                case "KJS_RELOAD" -> {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "reload");
                    ServerHandler.ok(player, "Reloading...");
                }
                case "KJS_HIDDEN_SET" -> hiddenSet(player, data);
                case "KJS_EVENTS_SET" -> eventsSet(player, data);
                case "MOB_WHERE" -> mobWhere(player, server, id);
                case "WORLDGEN_IN" -> worldgenIn(player, server, id);
                default -> {
                    return false;
                }
            }
        } catch (Exception e) {
            ServerHandler.fail(player, "KubeJS forge error: " + e.getMessage());
        }
        return true;
    }

    // ------------------------------------------------------------ files

    private static Path store(String name) {
        return FMLPaths.CONFIGDIR.get().resolve("kubedvisual").resolve("kubejs").resolve(name);
    }

    private static Path script(String folder, String name) {
        return FMLPaths.GAMEDIR.get().resolve("kubejs").resolve(folder).resolve(name);
    }

    private static JsonElement read(Path file, JsonElement fallback) {
        try {
            if (Files.isRegularFile(file)) {
                return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            // unreadable file: start again
        }
        return fallback;
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    private static String js(String s) {
        return s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ");
    }

    private static String num(JsonElement e) {
        double d = e.getAsDouble();
        return d == Math.floor(d) && Math.abs(d) < 1.0e9 ? String.valueOf((long) d) : String.valueOf(d);
    }

    // ------------------------------------------------------------ item and block properties

    /** id is "item|minecraft:stick" or "block|minecraft:stone". */
    private static String[] split(String id) {
        String[] parts = id.split("\\|", 2);
        return parts.length == 2 ? parts : new String[] {"item", id};
    }

    private static void propsGet(ServerPlayer player, String id) {
        String[] p = split(id);
        JsonObject all = read(store("props_" + p[0] + ".json"), new JsonObject()).getAsJsonObject();
        JsonObject mine = all.has(p[1]) && all.get(p[1]).isJsonObject() ? all.getAsJsonObject(p[1]) : new JsonObject();
        ServerHandler.send(player, "KJS_PROPS", id, mine.toString());
    }

    private static void propsList(ServerPlayer player, String kind) {
        JsonObject all = read(store("props_" + kind + ".json"), new JsonObject()).getAsJsonObject();
        JsonArray ids = new JsonArray();
        all.keySet().forEach(ids::add);
        ServerHandler.send(player, "KJS_PROPS_LIST", kind, ids.toString());
    }

    private static final java.util.regex.Pattern NEW_ID = java.util.regex.Pattern.compile("[a-z0-9_]{1,40}");

    private static void propsSet(ServerPlayer player, String id, String data) throws IOException {
        String[] p = split(id);
        String kind = p[0];
        boolean isNew = kind.startsWith("new");
        if (isNew) {
            if (!NEW_ID.matcher(p[1]).matches()) {
                ServerHandler.fail(player, "Use only lowercase letters, numbers and _ in the id.");
                return;
            }
        } else {
            ResourceLocation rl = ResourceLocation.tryParse(p[1]);
            Registry<?> registry = kind.equals("block") ? BuiltInRegistries.BLOCK
                    : kind.equals("mob") ? BuiltInRegistries.ENTITY_TYPE : BuiltInRegistries.ITEM;
            if (rl == null || !registry.containsKey(rl)) {
                ServerHandler.fail(player, "Unknown " + kind + ": " + p[1]);
                return;
            }
        }
        JsonObject props = JsonParser.parseString(data).getAsJsonObject();
        Path file = store("props_" + kind + ".json");
        JsonObject all = read(file, new JsonObject()).getAsJsonObject();
        if (props.size() == 0 && !isNew) {
            all.remove(p[1]);
        } else if (props.size() == 0) {
            all.remove(p[1]);
        } else {
            all.add(p[1], props);
        }
        if (isNew && props.size() == 0 && all.has(p[1])) {
            all.remove(p[1]);
        }
        write(file, GSON.toJson(all));
        String note = "Restart the game to apply (startup scripts only load at launch).";
        switch (kind) {
            case "item" -> regen(all, "startup_scripts", "kubed_visual_items.js", KubeJsData::itemScript);
            case "block" -> regen(all, "startup_scripts", "kubed_visual_blocks.js", KubeJsData::blockScript);
            case "newitem" -> regen(all, "startup_scripts", "kubed_visual_new_items.js", a -> registryScript(a, "item"));
            case "newblock" -> regen(all, "startup_scripts", "kubed_visual_new_blocks.js", a -> registryScript(a, "block"));
            case "newfluid" -> regen(all, "startup_scripts", "kubed_visual_new_fluids.js", a -> registryScript(a, "fluid"));
            case "mob" -> {
                regen(all, "server_scripts", "kubed_visual_mobs.js", KubeJsData::mobScript);
                note = "Type /reload (or press Reload). It applies to mobs that spawn afterwards.";
            }
            case "newadv" -> {
                writeAdvancements(all);
                note = "Type /reload in the game to get it.";
            }
            case "text" -> {
                regen(all, "client_scripts", "kubed_visual_tooltips.js", KubeJsData::tooltipScript);
                writeLang(all);
                note = "Press F3+T in the game to see the new names and tooltips.";
            }
            default -> {
                ServerHandler.fail(player, "Unknown kind: " + kind);
                return;
            }
        }
        ServerHandler.ok(player, props.size() == 0
                ? "Back to normal for " + p[1] + ". " + note
                : "Saved " + p[1] + ". " + note);
    }

    private static String mobScript(JsonObject all) {
        String[][] attrs = {{"maxHealth", "generic.max_health"}, {"attackDamage", "generic.attack_damage"},
                {"speed", "generic.movement_speed"}, {"armor", "generic.armor"}, {"followRange", "generic.follow_range"},
                {"knockbackResistance", "generic.knockback_resistance"}};
        StringBuilder sb = new StringBuilder(HEADER);
        for (Map.Entry<String, JsonElement> e : all.entrySet()) {
            JsonObject p = e.getValue().getAsJsonObject();
            sb.append("EntityEvents.spawned('").append(js(e.getKey())).append("', event => {\n");
            sb.append("  const e = event.entity\n");
            for (String[] a : attrs) {
                if (p.has(a[0])) {
                    sb.append("  Utils.server.runCommandSilent('attribute ' + e.uuid + ' minecraft:").append(a[1])
                            .append(" base set ").append(num(p.get(a[0]))).append("')\n");
                }
            }
            if (p.has("maxHealth")) {
                sb.append("  e.health = e.maxHealth\n");
            }
            sb.append("})\n\n");
        }
        return sb.toString();
    }

    private static JsonObject text(String t) {
        JsonObject o = new JsonObject();
        o.addProperty("text", t);
        return o;
    }

    /** One advancement file per entry, in the Kubed Visual data pack (data/kubedvisual/advancement). */
    private static void writeAdvancements(JsonObject all) throws IOException {
        Path dir = PackSetup.packDir().resolve("data").resolve("kubedvisual").resolve("advancement");
        if (Files.isDirectory(dir)) {
            try (java.util.stream.Stream<Path> walk = Files.list(dir)) {
                for (Path f : (Iterable<Path>) walk::iterator) {
                    if (f.getFileName().toString().endsWith(".json")) {
                        Files.delete(f);
                    }
                }
            }
        }
        for (Map.Entry<String, JsonElement> e : all.entrySet()) {
            JsonObject p = e.getValue().getAsJsonObject();
            JsonObject root = new JsonObject();
            root.addProperty("parent", "minecraft:story/root");
            JsonObject display = new JsonObject();
            JsonObject icon = new JsonObject();
            icon.addProperty("id", str(p, "icon", "minecraft:diamond"));
            display.add("icon", icon);
            display.add("title", text(str(p, "title", e.getKey().replace('_', ' '))));
            display.add("description", text(str(p, "description", "")));
            display.addProperty("frame", str(p, "frame", "task"));
            display.addProperty("show_toast", flag(p, "toast", true));
            display.addProperty("announce_to_chat", flag(p, "announce", true));
            display.addProperty("hidden", false);
            root.add("display", display);
            JsonObject criteria = new JsonObject();
            JsonObject criterion = new JsonObject();
            JsonObject conditions = new JsonObject();
            if (str(p, "trigger", "item").equals("kill")) {
                criterion.addProperty("trigger", "minecraft:player_killed_entity");
                JsonObject predicate = new JsonObject();
                predicate.addProperty("type", str(p, "mob", "minecraft:zombie"));
                JsonObject cond = new JsonObject();
                cond.addProperty("condition", "minecraft:entity_properties");
                cond.addProperty("entity", "this");
                cond.add("predicate", predicate);
                JsonArray list = new JsonArray();
                list.add(cond);
                conditions.add("entity", list);
            } else {
                criterion.addProperty("trigger", "minecraft:inventory_changed");
                JsonObject itemPredicate = new JsonObject();
                itemPredicate.addProperty("items", str(p, "item", "minecraft:diamond"));
                JsonArray list = new JsonArray();
                list.add(itemPredicate);
                conditions.add("items", list);
            }
            criterion.add("conditions", conditions);
            criteria.add("goal", criterion);
            root.add("criteria", criteria);
            if (p.has("experience")) {
                JsonObject rewards = new JsonObject();
                rewards.addProperty("experience", p.get("experience").getAsInt());
                root.add("rewards", rewards);
            }
            write(dir.resolve(e.getKey() + ".json"), GSON.toJson(root));
        }
    }

    // ------------------------------------------------------------ items hidden from the recipe viewer

    private static void hiddenGet(ServerPlayer player) {
        JsonElement list = read(store("hidden_items.json"), new JsonArray());
        ServerHandler.send(player, "KJS_HIDDEN", "all", list.isJsonArray() ? list.toString() : "[]");
    }

    private static void hiddenSet(ServerPlayer player, String data) throws IOException {
        JsonArray list = JsonParser.parseString(data).getAsJsonArray();
        write(store("hidden_items.json"), GSON.toJson(list));
        Path out = script("client_scripts", "kubed_visual_hidden.js");
        if (list.size() == 0) {
            Files.deleteIfExists(out);
        } else {
            StringBuilder sb = new StringBuilder(HEADER);
            sb.append("RecipeViewerEvents.removeEntries('item', event => {\n");
            for (JsonElement e : list) {
                sb.append("  event.remove('").append(js(e.getAsString())).append("')\n");
            }
            sb.append("})\n");
            write(out, sb.toString());
        }
        ServerHandler.ok(player, list.size() + " item(s) hidden from JEI/EMI/REI. Press F3+T to apply.");
    }

    private static void regen(JsonObject all, String folder, String name, java.util.function.Function<JsonObject, String> maker)
            throws IOException {
        Path out = script(folder, name);
        String text = all.size() == 0 ? null : maker.apply(all);
        if (text == null || text.isBlank()) {
            Files.deleteIfExists(out);
        } else {
            write(out, text);
        }
    }

    private static String str(JsonObject o, String key, String fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : fallback;
    }

    private static boolean flag(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }

    /** New items, blocks and fluids: StartupEvents.registry(kind, ...). */
    private static String registryScript(JsonObject all, String kind) {
        StringBuilder sb = new StringBuilder(HEADER);
        sb.append("StartupEvents.registry('").append(kind).append("', event => {\n");
        for (Map.Entry<String, JsonElement> e : all.entrySet()) {
            JsonObject p = e.getValue().getAsJsonObject();
            String id = e.getKey();
            String name = str(p, "displayName", id.replace('_', ' '));
            String itemType = kind.equals("item") ? str(p, "type", "basic") : "basic";
            sb.append("  event.create('").append(js(id)).append('\'')
                    .append(itemType.equals("basic") ? "" : ", '" + js(itemType) + "'").append(")\n");
            sb.append("    .displayName('").append(js(name)).append("')\n");
            switch (kind) {
                case "item" -> {
                    if (!itemType.equals("basic")) {
                        String tier = str(p, "tier", "iron");
                        boolean armor = itemType.equals("helmet") || itemType.equals("chestplate")
                                || itemType.equals("leggings") || itemType.equals("boots");
                        if (armor && tier.equals("wood")) {
                            tier = "leather";
                        } else if (armor && tier.equals("stone")) {
                            tier = "chainmail";
                        }
                        sb.append("    .tier('").append(js(tier)).append("')\n");
                        boolean tool = itemType.equals("sword") || itemType.equals("pickaxe") || itemType.equals("axe")
                                || itemType.equals("shovel") || itemType.equals("hoe");
                        if (tool && p.has("attackDamageBonus")) {
                            sb.append("    .attackDamageBonus(").append(num(p.get("attackDamageBonus"))).append(")\n");
                        }
                        if (tool && p.has("toolSpeed")) {
                            sb.append("    .speed(").append(num(p.get("toolSpeed"))).append(")\n");
                        }
                    }
                    String tex = str(p, "texture", "minecraft:stick");
                    if (!tex.equals("own")) {
                        ResourceLocation rl = ResourceLocation.tryParse(tex);
                        boolean blockItem = rl != null && BuiltInRegistries.ITEM.containsKey(rl)
                                && BuiltInRegistries.ITEM.get(rl) instanceof net.minecraft.world.item.BlockItem;
                        if (rl != null) {
                            sb.append(blockItem
                                    ? "    .parentModel('" + rl.getNamespace() + ":block/" + rl.getPath() + "')\n"
                                    : "    .texture('" + rl.getNamespace() + ":item/" + rl.getPath() + "')\n");
                        }
                    }
                    if (p.has("maxStackSize")) {
                        sb.append("    .maxStackSize(").append(num(p.get("maxStackSize"))).append(")\n");
                    }
                    if (p.has("rarity")) {
                        sb.append("    .rarity('").append(js(p.get("rarity").getAsString())).append("')\n");
                    }
                    if (flag(p, "glow", false)) {
                        sb.append("    .glow(true)\n");
                    }
                    if (p.has("burnTime")) {
                        sb.append("    .burnTime(").append(num(p.get("burnTime"))).append(")\n");
                    }
                    if (p.has("hunger") || p.has("saturation")) {
                        sb.append("    .food(food => { food.hunger(").append(p.has("hunger") ? num(p.get("hunger")) : "1")
                                .append("); food.saturation(").append(p.has("saturation") ? num(p.get("saturation")) : "0.3")
                                .append(") })\n");
                    }
                }
                case "block" -> {
                    ResourceLocation rl = ResourceLocation.tryParse(str(p, "texture", "minecraft:stone"));
                    if (rl != null) {
                        sb.append("    .model('").append(rl.getNamespace()).append(":block/").append(rl.getPath()).append("')\n");
                    }
                    sb.append("    .hardness(").append(p.has("hardness") ? num(p.get("hardness")) : "1.5").append(")\n");
                    sb.append("    .resistance(").append(p.has("resistance") ? num(p.get("resistance")) : "6").append(")\n");
                    if (flag(p, "requiresTool", false)) {
                        sb.append("    .requiresTool(true)\n");
                    }
                }
                default -> {
                    String color = str(p, "color", "FF0000").replaceAll("[^0-9a-fA-F]", "");
                    if (color.length() != 6) {
                        color = "FF0000";
                    }
                    sb.append("    .").append(str(p, "style", "thick").equals("thin") ? "thinTexture" : "thickTexture")
                            .append("(0x").append(color).append(")\n");
                    sb.append("    .bucketColor(0x").append(color).append(")\n");
                    if (!flag(p, "bucket", true)) {
                        sb.append("    .noBucket()\n");
                    }
                    if (!flag(p, "placeable", true)) {
                        sb.append("    .noBlock()\n");
                    }
                }
            }
            sb.append("\n");
        }
        sb.append("})\n");
        return sb.toString();
    }

    /** Tooltip lines: a client script. */
    private static String tooltipScript(JsonObject all) {
        StringBuilder body = new StringBuilder();
        for (Map.Entry<String, JsonElement> e : all.entrySet()) {
            JsonObject p = e.getValue().getAsJsonObject();
            StringBuilder lines = new StringBuilder();
            for (String k : new String[] {"tip1", "tip2", "tip3"}) {
                String t = str(p, k, "");
                if (!t.isEmpty()) {
                    lines.append(lines.length() > 0 ? ", " : "").append("Text.gray('").append(js(t)).append("')");
                }
            }
            if (lines.length() > 0) {
                body.append("  event.add('").append(js(e.getKey())).append("', [").append(lines).append("])\n");
            }
        }
        if (body.length() == 0) {
            return null;
        }
        return HEADER + "ItemEvents.modifyTooltips(event => {\n" + body + "})\n";
    }

    /** New names: written into kubejs/assets/<namespace>/lang/en_us.json (only the keys we manage). */
    private static void writeLang(JsonObject all) throws IOException {
        Path managedFile = store("lang_managed.json");
        JsonObject managed = read(managedFile, new JsonObject()).getAsJsonObject();   // namespace -> [keys]
        Map<String, JsonObject> wanted = new java.util.HashMap<>();
        for (Map.Entry<String, JsonElement> e : all.entrySet()) {
            JsonObject p = e.getValue().getAsJsonObject();
            String name = str(p, "name", "");
            ResourceLocation rl = ResourceLocation.tryParse(e.getKey());
            if (name.isEmpty() || rl == null) {
                continue;
            }
            String key;
            if (BuiltInRegistries.ITEM.containsKey(rl)) {
                key = BuiltInRegistries.ITEM.get(rl).getDescriptionId();
            } else {
                continue;
            }
            wanted.computeIfAbsent(rl.getNamespace(), k -> new JsonObject()).addProperty(key, name);
        }
        java.util.Set<String> namespaces = new java.util.HashSet<>(managed.keySet());
        namespaces.addAll(wanted.keySet());
        JsonObject newManaged = new JsonObject();
        for (String ns : namespaces) {
            Path langFile = script("assets", ns + "/lang/en_us.json");
            JsonObject lang = read(langFile, new JsonObject()).getAsJsonObject();
            if (managed.has(ns)) {
                for (JsonElement k : managed.getAsJsonArray(ns)) {
                    lang.remove(k.getAsString());
                }
            }
            JsonArray keys = new JsonArray();
            JsonObject mine = wanted.get(ns);
            if (mine != null) {
                for (Map.Entry<String, JsonElement> e : mine.entrySet()) {
                    lang.add(e.getKey(), e.getValue());
                    keys.add(e.getKey());
                }
                newManaged.add(ns, keys);
            }
            if (lang.size() == 0) {
                Files.deleteIfExists(langFile);
            } else {
                write(langFile, GSON.toJson(lang));
            }
        }
        write(managedFile, GSON.toJson(newManaged));
    }

    private static void line(StringBuilder sb, String text) {
        sb.append("    ").append(text).append('\n');
    }

    private static String itemScript(JsonObject all) {
        StringBuilder sb = new StringBuilder(HEADER);
        sb.append("ItemEvents.modification(event => {\n");
        for (Map.Entry<String, JsonElement> e : all.entrySet()) {
            JsonObject p = e.getValue().getAsJsonObject();
            sb.append("  event.modify('").append(js(e.getKey())).append("', item => {\n");
            if (p.has("maxStackSize")) {
                line(sb, "item.maxStackSize = " + num(p.get("maxStackSize")));
            }
            if (p.has("maxDamage")) {
                line(sb, "item.maxDamage = " + num(p.get("maxDamage")));
            }
            if (p.has("burnTime")) {
                line(sb, "item.burnTime = " + num(p.get("burnTime")));
            }
            if (p.has("fireResistant")) {
                line(sb, "item.fireResistant = " + p.get("fireResistant").getAsBoolean());
            }
            if (p.has("rarity")) {
                line(sb, "item.rarity = '" + js(p.get("rarity").getAsString().toUpperCase()) + "'");
            }
            if (p.has("removeFood") && p.get("removeFood").getAsBoolean()) {
                line(sb, "item.foodProperties = null");
            } else if (p.has("hunger") || p.has("saturation") || p.has("alwaysEdible") || p.has("fastToEat")) {
                StringBuilder food = new StringBuilder("item.foodProperties = food => { ");
                food.append("food.hunger(").append(p.has("hunger") ? num(p.get("hunger")) : "1").append("); ");
                food.append("food.saturation(").append(p.has("saturation") ? num(p.get("saturation")) : "0.3").append("); ");
                if (p.has("alwaysEdible") && p.get("alwaysEdible").getAsBoolean()) {
                    food.append("food.alwaysEdible(); ");
                }
                if (p.has("fastToEat") && p.get("fastToEat").getAsBoolean()) {
                    food.append("food.fastToEat(); ");
                }
                food.append("}");
                line(sb, food.toString());
            }
            sb.append("  })\n");
        }
        sb.append("})\n");
        return sb.toString();
    }

    private static String blockScript(JsonObject all) {
        StringBuilder sb = new StringBuilder(HEADER);
        sb.append("BlockEvents.modification(event => {\n");
        for (Map.Entry<String, JsonElement> e : all.entrySet()) {
            JsonObject p = e.getValue().getAsJsonObject();
            sb.append("  event.modify('").append(js(e.getKey())).append("', block => {\n");
            for (String key : new String[] {"destroySpeed", "explosionResistance", "lightEmission", "friction",
                    "speedFactor", "jumpFactor"}) {
                if (p.has(key)) {
                    line(sb, "block." + key + " = " + num(p.get(key)));
                }
            }
            for (String key : new String[] {"hasCollision", "requiredTool"}) {
                if (p.has(key)) {
                    line(sb, "block." + key + " = " + p.get(key).getAsBoolean());
                }
            }
            sb.append("  })\n");
        }
        sb.append("})\n");
        return sb.toString();
    }

    // ------------------------------------------------------------ events (rules)

    private static void eventsGet(ServerPlayer player) {
        JsonElement rules = read(store("events.json"), new JsonArray());
        ServerHandler.send(player, "KJS_EVENTS", "all", rules.isJsonArray() ? rules.toString() : "[]");
    }

    private static void eventsSet(ServerPlayer player, String data) throws IOException {
        JsonArray rules = JsonParser.parseString(data).getAsJsonArray();
        write(store("events.json"), GSON.toJson(rules));
        Path out = script("server_scripts", "kubed_visual_events.js");
        if (rules.size() == 0) {
            Files.deleteIfExists(out);
            ServerHandler.ok(player, "No rules left; the script file was removed. Type /reload to apply.");
        } else {
            write(out, eventsScript(rules));
            ServerHandler.ok(player, "Saved " + rules.size() + " rule(s) to kubejs/server_scripts. Type /reload to apply.");
        }
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    /** The event call and where the player is, for each trigger. */
    private static String[] trigger(String t) {
        return switch (t) {
            case "player_login" -> new String[] {"PlayerEvents.loggedIn", "event.player", "no"};
            case "player_respawn" -> new String[] {"PlayerEvents.respawned", "event.player", "no"};
            case "player_chat" -> new String[] {"PlayerEvents.chat", "event.player", "no"};
            case "block_break" -> new String[] {"BlockEvents.broken", "event.player", "filter"};
            case "block_place" -> new String[] {"BlockEvents.placed", "event.player", "filter"};
            case "block_right_click" -> new String[] {"BlockEvents.rightClicked", "event.player", "filter"};
            case "item_right_click" -> new String[] {"ItemEvents.rightClicked", "event.player", "filter"};
            case "item_pickup" -> new String[] {"ItemEvents.pickedUp", "event.player", "filter"};
            case "entity_death" -> new String[] {"EntityEvents.death", "event.source.player", "filter"};
            case "entity_hurt" -> new String[] {"EntityEvents.hurt", "event.source.player", "filter"};
            case "command" -> new String[] {"", "ctx.source.player", "command"};
            case "player_death" -> new String[] {"EntityEvents.death", "event.entity", "fixed:minecraft:player"};
            case "timer" -> new String[] {"", "p", "timer"};
            default -> null;
        };
    }

    /** The lines for the action of one rule, indented by two more spaces than the callback. */
    private static String actionCode(JsonObject r, String playerExpr, String indent, String bail) {
        String action = str(r, "action");
        boolean needsPlayer = !action.equals("command") && !action.equals("cancel");
        StringBuilder sb = new StringBuilder();
        sb.append(indent).append("const player = ").append(playerExpr).append('\n');
        if (needsPlayer) {
            sb.append(indent).append("if (!player) ").append(bail).append('\n');
        }
        String text = js(str(r, "text"));
        String who = "(player ? player.username : '')";
        switch (action) {
            case "message" -> sb.append(indent).append("player.tell('").append(text)
                    .append("'.replace('{player}', player.username))\n");
            case "give_item" -> sb.append(indent).append("player.give(Item.of('").append(js(str(r, "item"))).append("', ")
                    .append(r.has("count") ? num(r.get("count")) : "1").append("))\n");
            case "command" -> sb.append(indent).append("Utils.server.runCommandSilent('").append(text)
                    .append("'.replace('{player}', ").append(who).append("))\n");
            case "cancel" -> sb.append(indent).append("event.cancel()\n");
            default -> { }
        }
        return sb.toString();
    }

    private static String eventsScript(JsonArray rules) {
        StringBuilder sb = new StringBuilder(HEADER);
        StringBuilder commands = new StringBuilder();
        for (JsonElement el : rules) {
            JsonObject r = el.getAsJsonObject();
            String[] t = trigger(str(r, "trigger"));
            if (t == null) {
                continue;
            }
            String filter = str(r, "filter");
            if (t[2].equals("command")) {
                String name = filter.replaceAll("[^a-z0-9_]", "");
                if (!name.isEmpty()) {
                    commands.append("  event.register(Commands.literal('").append(name).append("').executes(ctx => {\n")
                            .append(actionCode(r, t[1], "    ", "return 0"))
                            .append("    return 1\n  }))\n");
                }
                continue;
            }
            if (t[2].equals("timer")) {
                int seconds = 60;
                try {
                    seconds = Math.max(1, Integer.parseInt(filter.trim()));
                } catch (NumberFormatException ignored) {
                    // keep 60
                }
                sb.append("ServerEvents.tick(event => {\n  if (event.server.tickCount % ").append(seconds * 20)
                        .append(" !== 0) return\n  event.server.players.forEach(p => {\n")
                        .append(actionCode(r, "p", "    ", "return"))
                        .append("  })\n})\n\n");
                continue;
            }
            sb.append(t[0]).append('(');
            if (t[2].startsWith("fixed:")) {
                sb.append('\'').append(t[2].substring(6)).append("', ");
            } else if (!filter.isEmpty() && t[2].equals("filter")) {
                sb.append('\'').append(js(filter)).append("', ");
            }
            sb.append("event => {\n");
            sb.append(actionCode(r, t[1], "  ", "return"));
            sb.append("})\n\n");
        }
        if (commands.length() > 0) {
            sb.append("ServerEvents.commandRegistry(event => {\n  const { commands: Commands } = event\n")
                    .append(commands).append("})\n");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ what generates in a biome

    private static void worldgenIn(ServerPlayer player, MinecraftServer server, String biomeId) {
        ResourceLocation rl = ResourceLocation.tryParse(biomeId);
        Registry<Biome> biomes = server.registryAccess().registryOrThrow(Registries.BIOME);
        java.util.Optional<net.minecraft.core.Holder.Reference<Biome>> holder =
                rl == null ? java.util.Optional.empty() : biomes.getHolder(rl);
        if (holder.isEmpty()) {
            ServerHandler.send(player, "WORLDGEN_IN_ERROR", biomeId, "Unknown biome.");
            return;
        }
        JsonObject result = new JsonObject();
        JsonArray structures = new JsonArray();
        Registry<net.minecraft.world.level.levelgen.structure.Structure> registry =
                server.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (Map.Entry<net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.structure.Structure>,
                net.minecraft.world.level.levelgen.structure.Structure> e : registry.entrySet()) {
            if (e.getValue().biomes().contains(holder.get())) {
                structures.add(e.getKey().location().toString());
            }
        }
        JsonArray features = new JsonArray();
        for (net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.placement.PlacedFeature> set
                : holder.get().value().getGenerationSettings().features()) {
            for (net.minecraft.core.Holder<net.minecraft.world.level.levelgen.placement.PlacedFeature> h : set) {
                h.unwrapKey().ifPresent(k -> features.add(k.location().toString()));
            }
        }
        result.add("structures", structures);
        result.add("features", features);
        ServerHandler.send(player, "WORLDGEN_IN", biomeId, result.toString());
    }

    // ------------------------------------------------------------ where does a mob spawn

    private static void mobWhere(ServerPlayer player, MinecraftServer server, String idText) {
        ResourceLocation id = ResourceLocation.tryParse(idText);
        EntityType<?> type = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null) {
            ServerHandler.send(player, "MOB_WHERE_ERROR", idText, "Unknown mob.");
            return;
        }
        JsonObject result = new JsonObject();
        Registry<Biome> biomes = server.registryAccess().registryOrThrow(Registries.BIOME);
        for (Map.Entry<net.minecraft.resources.ResourceKey<Biome>, Biome> e : biomes.entrySet()) {
            MobSpawnSettings settings = e.getValue().getMobSettings();
            JsonArray here = new JsonArray();
            for (MobCategory category : MobCategory.values()) {
                for (MobSpawnSettings.SpawnerData data : settings.getMobs(category).unwrap()) {
                    if (data.type == type) {
                        JsonObject o = new JsonObject();
                        o.addProperty("category", category.getName());
                        o.addProperty("weight", data.getWeight().asInt());
                        o.addProperty("min", data.minCount);
                        o.addProperty("max", data.maxCount);
                        here.add(o);
                    }
                }
            }
            if (here.size() > 0) {
                result.add(e.getKey().location().toString(), here);
            }
        }
        ServerHandler.send(player, "MOB_WHERE", idText, result.toString());
    }
}
