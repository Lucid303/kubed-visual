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
                case "KJS_EVENTS_GET" -> eventsGet(player);
                case "KJS_EVENTS_SET" -> eventsSet(player, data);
                case "MOB_WHERE" -> mobWhere(player, server, id);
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

    private static void propsSet(ServerPlayer player, String id, String data) throws IOException {
        String[] p = split(id);
        ResourceLocation rl = ResourceLocation.tryParse(p[1]);
        Registry<?> registry = p[0].equals("block") ? BuiltInRegistries.BLOCK : BuiltInRegistries.ITEM;
        if (rl == null || !registry.containsKey(rl)) {
            ServerHandler.fail(player, "Unknown " + p[0] + ": " + p[1]);
            return;
        }
        JsonObject props = JsonParser.parseString(data).getAsJsonObject();
        Path file = store("props_" + p[0] + ".json");
        JsonObject all = read(file, new JsonObject()).getAsJsonObject();
        if (props.size() == 0) {
            all.remove(p[1]);
        } else {
            all.add(p[1], props);
        }
        write(file, GSON.toJson(all));
        boolean block = p[0].equals("block");
        Path out = script("startup_scripts", block ? "kubed_visual_blocks.js" : "kubed_visual_items.js");
        if (all.size() == 0) {
            Files.deleteIfExists(out);
        } else {
            write(out, block ? blockScript(all) : itemScript(all));
        }
        ServerHandler.ok(player, props.size() == 0
                ? "Back to normal for " + p[1] + ". Restart the game to apply."
                : "Saved " + p[1] + " to kubejs/startup_scripts. Restart the game to apply (startup scripts only load at launch).");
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
            default -> null;
        };
    }

    private static String eventsScript(JsonArray rules) {
        StringBuilder sb = new StringBuilder(HEADER);
        for (JsonElement el : rules) {
            JsonObject r = el.getAsJsonObject();
            String[] t = trigger(str(r, "trigger"));
            if (t == null) {
                continue;
            }
            String filter = str(r, "filter");
            sb.append(t[0]).append('(');
            if (!filter.isEmpty() && t[2].equals("filter")) {
                sb.append('\'').append(js(filter)).append("', ");
            }
            sb.append("event => {\n");
            String action = str(r, "action");
            boolean needsPlayer = !action.equals("command") && !action.equals("cancel");
            sb.append("  const player = ").append(t[1]).append('\n');
            if (needsPlayer) {
                sb.append("  if (!player) return\n");
            }
            String text = js(str(r, "text"));
            String who = "(player ? player.username : '')";
            switch (action) {
                case "message" -> sb.append("  player.tell('").append(text).append("'.replace('{player}', player.username))\n");
                case "give_item" -> sb.append("  player.give(Item.of('").append(js(str(r, "item"))).append("', ")
                        .append(r.has("count") ? num(r.get("count")) : "1").append("))\n");
                case "command" -> sb.append("  Utils.server.runCommandSilent('").append(text).append("'.replace('{player}', ")
                        .append(who).append("))\n");
                case "cancel" -> sb.append("  event.cancel()\n");
                default -> { }
            }
            sb.append("})\n\n");
        }
        return sb.toString();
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
