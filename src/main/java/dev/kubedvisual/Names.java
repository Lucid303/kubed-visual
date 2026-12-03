package dev.kubedvisual;

import net.minecraft.client.resources.language.I18n;

/** Turns technical names like "ars_nouveau:mana_boost" into readable ones like "Mana Boost". */
public final class Names {
    private Names() {}

    /** "minecraft:oak_planks" -> "Oak Planks", "c:ingots/iron" -> "Ingots / Iron", "#minecraft:logs" -> "Logs". */
    public static String pretty(String id) {
        if (id == null) {
            return "";
        }
        String path = id.startsWith("#") ? id.substring(1) : id;
        int colon = path.indexOf(':');
        if (colon >= 0) {
            path = path.substring(colon + 1);
        }
        StringBuilder out = new StringBuilder();
        for (String segment : path.split("/")) {
            if (out.length() > 0) {
                out.append(" / ");
            }
            boolean first = true;
            for (String word : segment.split("[_ ]+")) {
                if (word.isEmpty()) {
                    continue;
                }
                if (!first) {
                    out.append(' ');
                }
                out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
                first = false;
            }
        }
        return out.toString();
    }

    /** "Ars Nouveau" for "ars_nouveau". */
    public static String modName(String namespace) {
        try {
            return net.neoforged.fml.ModList.get().getModContainerById(namespace)
                    .map(c -> c.getModInfo().getDisplayName()).orElse(namespace);
        } catch (Exception e) {
            return namespace;
        }
    }

    private static String suffix(String id) {
        String clean = id.startsWith("#") ? id.substring(1) : id;
        int colon = clean.indexOf(':');
        String ns = colon > 0 ? clean.substring(0, colon) : "minecraft";
        return ns.equals("minecraft") ? "" : "  (" + modName(ns) + ")";
    }

    /** Readable name, plus the mod it comes from when it is not from Minecraft itself. */
    public static String prettyWithMod(String id) {
        return pretty(id) + suffix(id);
    }

    /** The game's own translated name when there is one (enchantments, biomes, mobs), otherwise a readable version of the id. */
    public static String display(String translationPrefix, String id) {
        if (id == null) {
            return "";
        }
        String clean = id.startsWith("#") ? id.substring(1) : id;
        int colon = clean.indexOf(':');
        String ns = colon >= 0 ? clean.substring(0, colon) : "minecraft";
        String path = colon >= 0 ? clean.substring(colon + 1) : clean;
        String key = translationPrefix + "." + ns + "." + path.replace('/', '.');
        try {
            if (I18n.exists(key)) {
                return I18n.get(key);
            }
        } catch (Exception ignored) {
            // fall back below
        }
        return pretty(id) + suffix(id);
    }
}
