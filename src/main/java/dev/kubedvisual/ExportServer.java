package dev.kubedvisual;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Pack Export: zips everything Kubed Visual changed into one file.
 * The zip contains config/kubedvisual/... so it can be dropped into an instance (or a modpack's
 * "overrides" folder) and everything works the same on the other side.
 */
public final class ExportServer {
    private ExportServer() {}

    /** Zips config/kubedvisual into <game folder>/kubedvisual-exports. Returns the zip, or null when there is nothing to zip. */
    public static Path createZip(String prefix) throws IOException {
        Path config = FMLPaths.CONFIGDIR.get().resolve("kubedvisual");
        if (!Files.exists(config)) {
            return null;
        }
        Path outDir = FMLPaths.GAMEDIR.get().resolve("kubedvisual-exports");
        Files.createDirectories(outDir);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        Path zip = outDir.resolve(prefix + stamp + ".zip");

        List<Path> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(config)) {
            walk.filter(Files::isRegularFile).forEach(files::add);
        }
        try (OutputStream raw = Files.newOutputStream(zip); ZipOutputStream out = new ZipOutputStream(raw)) {
            for (Path f : files) {
                if (f.getFileName().toString().equals("history.json")) {
                    continue;   // the history is personal; it is not needed in a shared pack
                }
                String rel = "config/kubedvisual/" + config.relativize(f).toString().replace('\\', '/');
                out.putNextEntry(new ZipEntry(rel));
                Files.copy(f, out);
                out.closeEntry();
            }
            String readme = "Kubed Visual export\n\n"
                    + "Copy the 'config' folder from this zip into your Minecraft instance folder\n"
                    + "(or into your modpack's 'overrides' folder) and install the Kubed Visual mod.\n"
                    + "Everything you changed will be applied automatically.\n";
            out.putNextEntry(new ZipEntry("README.txt"));
            out.write(readme.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.closeEntry();
        }
        return zip;
    }

    public static void export(ServerPlayer player, MinecraftServer server) {
        try {
            Path zip = createZip("kubedvisual-export-");
            if (zip == null) {
                ServerHandler.fail(player, "There is nothing to export yet: you have not changed anything.");
                return;
            }
            ServerHandler.send(player, "EXPORT_DONE", "", zip.toAbsolutePath().toString());
            ServerHandler.ok(player, "Exported to " + zip.toAbsolutePath());
        } catch (IOException e) {
            KubedVisual.LOGGER.error("Kubed Visual export failed", e);
            ServerHandler.fail(player, "Export failed: " + e.getMessage());
        }
    }
}
