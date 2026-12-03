package dev.kubedvisual;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Collectors;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;

/**
 * Which mobs spawn in a biome (server side). The biome file is copied into the overlay pack with a new "spawners"
 * list. Minecraft reads biomes when a world loads, so this needs leaving and re-entering the world.
 */
public final class SpawnServer {
    private SpawnServer() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String DIR = "worldgen/biome";

    public static boolean handle(String action, ServerPlayer player, MinecraftServer server, String id, String data) {
        try {
            switch (action) {
                case "SPAWN_GET" -> get(player, server, id);
                case "SPAWN_SET" -> set(player, server, id, data);
                case "SPAWN_RESTORE" -> restore(player, id);
                default -> {
                    return false;
                }
            }
        } catch (Exception e) {
            ServerHandler.fail(player, "Spawn error: " + e.getMessage());
        }
        return true;
    }

    private static ResourceLocation fileLoc(ResourceLocation id) {
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), DIR + "/" + id.getPath() + ".json");
    }

    private static Path overlay(ResourceLocation id) {
        Path base = PackSetup.packDir().toAbsolutePath().normalize();
        Path file = base.resolve("data").resolve(id.getNamespace()).resolve(DIR)
                .resolve(id.getPath() + ".json").normalize();
        return file.startsWith(base) ? file : null;
    }

    private static String read(MinecraftServer server, ResourceLocation id) {
        Optional<Resource> res = server.getResourceManager().getResource(fileLoc(id));
        if (res.isEmpty()) {
            return null;
        }
        try (BufferedReader reader = res.get().openAsReader()) {
            return reader.lines().collect(Collectors.joining("\n"));
        } catch (IOException e) {
            return null;
        }
    }

    private static void get(ServerPlayer player, MinecraftServer server, String idText) {
        ResourceLocation id = ResourceLocation.tryParse(idText);
        String text = id == null ? null : read(server, id);
        if (text == null) {
            ServerHandler.send(player, "SPAWN_ERROR", idText, "That biome's file could not be found.");
            return;
        }
        JsonObject biome = JsonParser.parseString(text).getAsJsonObject();
        JsonObject spawners = biome.has("spawners") && biome.get("spawners").isJsonObject()
                ? biome.getAsJsonObject("spawners") : new JsonObject();
        ServerHandler.send(player, "SPAWN", idText, spawners.toString());
    }

    private static void set(ServerPlayer player, MinecraftServer server, String idText, String data) throws IOException {
        ResourceLocation id = ResourceLocation.tryParse(idText);
        Path file = id == null ? null : overlay(id);
        String text = id == null ? null : read(server, id);
        if (file == null || text == null) {
            ServerHandler.fail(player, "That biome's file could not be found.");
            return;
        }
        JsonObject spawners = JsonParser.parseString(data).getAsJsonObject();
        for (var category : spawners.entrySet()) {
            for (JsonElement e : category.getValue().getAsJsonArray()) {
                ResourceLocation type = ResourceLocation.tryParse(e.getAsJsonObject().get("type").getAsString());
                if (type == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(type)) {
                    ServerHandler.fail(player, "Unknown mob: " + e.getAsJsonObject().get("type").getAsString());
                    return;
                }
            }
        }
        JsonObject biome = JsonParser.parseString(text).getAsJsonObject();
        String before = biome.has("spawners") ? biome.get("spawners").toString() : "{}";
        biome.add("spawners", spawners);
        Files.createDirectories(file.getParent());
        Files.writeString(file, GSON.toJson(biome));
        History.add(player.getGameProfile().getName(), "SPAWN_SET", id.toString(), before, spawners.toString());
        ServerHandler.ok(player, "Saved. Leave and re-enter the world for the new spawns in " + id + " (only newly generated land).");
    }

    private static void restore(ServerPlayer player, String idText) throws IOException {
        ResourceLocation id = ResourceLocation.tryParse(idText);
        Path file = id == null ? null : overlay(id);
        if (file == null || !Files.deleteIfExists(file)) {
            ServerHandler.fail(player, "There is no edit of that biome's spawns to undo.");
            return;
        }
        History.add(player.getGameProfile().getName(), "SPAWN_RESTORE", id.toString(), "", "");
        ServerHandler.ok(player, "Put back the original spawns of " + id + ". Re-enter the world to apply.");
    }
}
