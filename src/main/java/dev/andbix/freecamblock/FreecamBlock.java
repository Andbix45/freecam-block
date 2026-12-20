package dev.andbix.freecamblock;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class FreecamBlock extends JavaPlugin {

    private ProbeManager probeManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        SignProtocol protocol;
        try {
            protocol = SignProtocol.resolve();
        } catch (Throwable t) {
            getLogger().severe("Incompatible server/Minecraft version (" + getServer().getVersion() + "): " + t.getMessage());
            throw new IllegalStateException("FreecamBlock is not compatible with this server version.", t);
        }

        ServerPlatform platform = ServerPlatform.detect(this, protocol);
        ProbeConfig config = ProbeConfig.load(loadSignatures(), getConfig(), platform);
        if (config.isEmpty()) {
            getLogger().info("No mod detections are enabled.");
            return;
        }

        probeManager = new ProbeManager(this, config, protocol, platform);
        getServer().getPluginManager().registerEvents(probeManager, this);
    }

    @Override
    public void onDisable() {
        if (probeManager != null) {
            probeManager.shutdown();
            probeManager = null;
        }
    }

    private List<ModSignature> loadSignatures() {
        var resource = Objects.requireNonNull(getResource("signatures.yml"), "signatures.yml is missing.");
        try (Reader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            return ModSignature.loadAll(YamlConfiguration.loadConfiguration(reader));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
