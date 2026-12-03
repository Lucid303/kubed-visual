package dev.kubedvisual;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import net.neoforged.fml.loading.FMLPaths;

/** A saved list of every edit made with any forge, kept in config/kubedvisual/history.json. */
public final class History {
    private History() {}

    public static class Entry {
        public long seq;
        public String time;
        public String player;
        public String module;   // recipe, loot, biome, structure, station
        public String action;
        public String id;
        public String before;   // what it was ("" when it did not exist)
        public String after;    // what it is now
        public String json;     // same as "after" (older entries and re-apply use this)
    }

    private static final int MAX_ENTRIES = 150;
    private static final int MAX_TEXT = 20000;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static List<Entry> entries = null;
    private static long nextSeq = 1;

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("kubedvisual").resolve("history.json");
    }

    private static void load() {
        if (entries != null) {
            return;
        }
        entries = new ArrayList<>();
        Path f = file();
        if (Files.exists(f)) {
            try {
                Type type = new TypeToken<List<Entry>>() {}.getType();
                List<Entry> loaded = GSON.fromJson(Files.readString(f), type);
                if (loaded != null) {
                    entries.addAll(loaded);
                }
            } catch (Exception e) {
                KubedVisual.LOGGER.error("Kubed Visual could not read history.json", e);
            }
        }
        for (Entry e : entries) {
            nextSeq = Math.max(nextSeq, e.seq + 1);
        }
    }

    private static void save() {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, GSON.toJson(entries));
        } catch (IOException e) {
            KubedVisual.LOGGER.error("Kubed Visual could not write history.json", e);
        }
    }

    public static String moduleOf(String action) {
        if (action.startsWith("LOOT")) {
            return "loot";
        }
        if (action.startsWith("BIOME") || action.startsWith("SPAWN")) {
            return "biome";
        }
        if (action.startsWith("STRUCT")) {
            return "structure";
        }
        if (action.startsWith("RESET")) {
            return "all";
        }
        if (action.startsWith("STATION")) {
            return "station";
        }
        if (action.startsWith("TAG")) {
            return "tag";
        }
        if (action.startsWith("ENCH")) {
            return "enchantment";
        }
        if (action.startsWith("GEN")) {
            return "worldgen";
        }
        return "recipe";
    }

    private static String cut(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > MAX_TEXT ? "" : text;
    }

    public static void add(String player, String action, String id, String json) {
        add(player, action, id, "", json);
    }

    public static synchronized void add(String player, String action, String id, String before, String after) {
        load();
        Entry e = new Entry();
        e.seq = nextSeq++;
        e.time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        e.player = player;
        e.module = moduleOf(action);
        e.action = action;
        e.id = id;
        e.before = cut(before);
        e.after = cut(after);
        e.json = e.after;
        entries.add(e);
        while (entries.size() > MAX_ENTRIES) {
            entries.remove(0);
        }
        save();
    }

    public static synchronized boolean remove(long seq) {
        load();
        boolean removed = entries.removeIf(e -> e.seq == seq);
        if (removed) {
            save();
        }
        return removed;
    }

    public static synchronized void clear() {
        load();
        entries.clear();
        save();
    }

    /** Newest first. */
    public static synchronized List<Entry> recent(int max) {
        load();
        List<Entry> out = new ArrayList<>();
        for (int i = entries.size() - 1; i >= 0 && out.size() < max; i--) {
            out.add(entries.get(i));
        }
        return out;
    }

    public static synchronized Entry bySeq(long seq) {
        load();
        for (Entry e : entries) {
            if (e.seq == seq) {
                return e;
            }
        }
        return null;
    }
}
