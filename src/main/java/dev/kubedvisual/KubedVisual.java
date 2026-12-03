package dev.kubedvisual;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

/** Common (client + server) entry point of Kubed Visual. */
@Mod(KubedVisual.MODID)
public class KubedVisual {
    public static final String MODID = "kubedvisual";
    public static final Logger LOGGER = LogUtils.getLogger();

    public KubedVisual(IEventBus modBus) {
        migrateOldConfig();
        modBus.addListener(PackSetup::addPacks);
        modBus.addListener(Network::register);
        NeoForge.EVENT_BUS.addListener(StationEvents::onAnvil);
        NeoForge.EVENT_BUS.addListener(StationEvents::onGrindstone);
        NeoForge.EVENT_BUS.addListener(KubedVisual::onLogin);
        ModRecipes.SERIALIZERS.register(modBus);
        // Optional modules (only present in builds that include the "extras" source set)
        Extensions.tryInit("dev.kubedvisual.extras.ExtrasModule");
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BiomeServer.sendTo(player);
            ServerHandler.send(player, "STATION_SYNC", "", StationData.toSyncJson());
        }
    }

    /**
     * Copies the settings of an older World Forge / Recipe Forge install to config/kubedvisual the first time.
     * Names inside the copied .json files are updated to the new mod id so old edits keep working.
     */
    private static void migrateOldConfig() {
        try {
            Path newDir = FMLPaths.CONFIGDIR.get().resolve("kubedvisual");
            if (Files.exists(newDir)) {
                return;
            }
            Path oldDir = null;
            for (String name : new String[] {"worldforge", "recipeforge"}) {
                Path candidate = FMLPaths.CONFIGDIR.get().resolve(name);
                if (Files.exists(candidate)) {
                    oldDir = candidate;
                    break;
                }
            }
            if (oldDir == null) {
                return;
            }
            try (Stream<Path> walk = Files.walk(oldDir)) {
                for (Path p : (Iterable<Path>) walk::iterator) {
                    Path target = newDir.resolve(oldDir.relativize(p).toString());
                    if (Files.isDirectory(p)) {
                        Files.createDirectories(target);
                        continue;
                    }
                    Files.createDirectories(target.getParent());
                    String fileName = p.getFileName().toString();
                    if (fileName.endsWith(".json")) {
                        String text = Files.readString(p, java.nio.charset.StandardCharsets.UTF_8)
                                .replace("worldforge:", "kubedvisual:")
                                .replace("recipeforge:", "kubedvisual:")
                                .replace("worldforge_disabled", "kubedvisual_disabled")
                                .replace("worldforge_previous", "kubedvisual_previous");
                        Files.writeString(target, text, java.nio.charset.StandardCharsets.UTF_8);
                    } else {
                        Files.copy(p, target);
                    }
                }
            }
            LOGGER.info("Kubed Visual copied your old settings from config/{} to config/kubedvisual", oldDir.getFileName());
        } catch (IOException e) {
            LOGGER.error("Kubed Visual could not copy the old settings", e);
        }
    }
}
