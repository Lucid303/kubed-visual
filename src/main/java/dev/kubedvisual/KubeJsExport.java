package dev.kubedvisual;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;

/**
 * KubeJS Export: turns the changes made in Kubed Visual into files KubeJS understands.
 * Recipe changes become kubejs/server_scripts/kubed_visual_recipes.js (event.custom / event.remove).
 * Everything else that lives in the data pack (loot tables, tags, ...) is copied to kubejs/data, which KubeJS loads.
 */
public final class KubeJsExport {
    private KubeJsExport() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String SCRIPT_NAME = "kubed_visual_recipes.js";

    public static void export(ServerPlayer player, MinecraftServer server) {
        try {
            Path data = PackSetup.packDir().resolve("data");
            if (!Files.isDirectory(data)) {
                ServerHandler.fail(player, "There is nothing to export yet: you have not changed any recipes, loot or tags.");
                return;
            }
            Path kube = FMLPaths.GAMEDIR.get().resolve("kubejs");
            Path scriptDir = kube.resolve("server_scripts");
            Path dataOut = kube.resolve("data");
            Files.createDirectories(scriptDir);

            List<Path> files = new ArrayList<>();
            try (Stream<Path> walk = Files.walk(data)) {
                walk.filter(Files::isRegularFile).filter(p -> p.getFileName().toString().endsWith(".json")).forEach(files::add);
            }

            List<String> removes = new ArrayList<>();
            List<String> customs = new ArrayList<>();
            int copied = 0;
            for (Path f : files) {
                String rel = data.relativize(f).toString().replace('\\', '/');
                String[] parts = rel.split("/");
                if (parts.length >= 3 && parts[1].equals("recipe")) {
                    String id = parts[0] + ":" + rel.substring(parts[0].length() + "/recipe/".length(), rel.length() - ".json".length());
                    JsonElement json = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8));
                    if (isDisabled(json)) {
                        removes.add("  event.remove({ id: '" + js(id) + "' })");
                    } else {
                        String body = GSON.toJson(json).replace("\n", "\n  ");
                        customs.add("  event.custom(" + body + ").id('" + js(id) + "')");
                    }
                } else {
                    Path target = dataOut.resolve(rel);
                    Files.createDirectories(target.getParent());
                    Files.copy(f, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    copied++;
                }
            }

            Path script = scriptDir.resolve(SCRIPT_NAME);
            if (removes.isEmpty() && customs.isEmpty()) {
                Files.deleteIfExists(script);
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append("// Written by Kubed Visual. Export again to update this file; put your own code in a different file.\n");
                sb.append("ServerEvents.recipes(event => {\n");
                if (!removes.isEmpty()) {
                    sb.append("  // recipes you disabled\n");
                    removes.forEach(l -> sb.append(l).append('\n'));
                }
                if (!customs.isEmpty()) {
                    sb.append("  // recipes you added or changed\n");
                    customs.forEach(l -> sb.append(l).append('\n'));
                }
                sb.append("})\n");
                Files.writeString(script, sb.toString(), StandardCharsets.UTF_8);
            }

            ServerHandler.ok(player, "KubeJS export done: " + customs.size() + " changed and " + removes.size()
                    + " disabled recipes in kubejs/server_scripts/" + SCRIPT_NAME + ", " + copied
                    + " data files copied to kubejs/data. Type /reload to load them.");
        } catch (IOException | RuntimeException e) {
            KubedVisual.LOGGER.error("Kubed Visual KubeJS export failed", e);
            ServerHandler.fail(player, "KubeJS export failed: " + e.getMessage());
        }
    }

    /** A recipe file that is switched off with a "neoforge:false" condition. */
    private static boolean isDisabled(JsonElement json) {
        if (!json.isJsonObject()) {
            return false;
        }
        JsonElement conditions = json.getAsJsonObject().get("neoforge:conditions");
        if (conditions == null || !conditions.isJsonArray()) {
            return false;
        }
        JsonArray array = conditions.getAsJsonArray();
        for (JsonElement c : array) {
            if (c.isJsonObject()) {
                JsonObject o = c.getAsJsonObject();
                if (o.has("type") && o.get("type").getAsString().equals("neoforge:false")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String js(String s) {
        return s.replace("\\", "\\\\").replace("'", "\\'");
    }
}
