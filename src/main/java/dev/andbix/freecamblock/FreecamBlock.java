package dev.andbix.freecamblock;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class FreecamBlock extends JavaPlugin implements Listener {

    private static final long TIMEOUT_TICKS = 10 * 20;

    private record ActiveCheck(SignProbe probe, BukkitTask timeout) {}

    private final Map<UUID, ActiveCheck> activeChecks = new HashMap<>();
    private ModSignature signature;
    private Component kickMessage;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        kickMessage = MiniMessage.miniMessage().deserialize(getConfig().getString("kick-message"));
        signature = loadSignature();
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() {
        for (ActiveCheck check : List.copyOf(activeChecks.values())) {
            endCheck(check.probe());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        startCheck(((CraftPlayer) event.getPlayer()).getHandle());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancelCheck(event.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        cancelCheck(event.getPlayer());
    }

    private void startCheck(ServerPlayer player) {
        BlockPos signPos = player.blockPosition().below(2);
        if (player.level().isOutsideBuildHeight(signPos)) {
            return;
        }

        SignProbe probe = new SignProbe(player, signPos, signature, this::onProbeResponse);
        BukkitTask timeout = getServer().getScheduler().runTaskLater(this, () -> endCheck(probe), TIMEOUT_TICKS);
        activeChecks.put(player.getUUID(), new ActiveCheck(probe, timeout));
        probe.attach();
    }

    private void cancelCheck(Player player) {
        ActiveCheck check = activeChecks.get(player.getUniqueId());
        if (check != null) {
            endCheck(check.probe());
        }
    }

    private boolean endCheck(SignProbe probe) {
        UUID playerId = probe.player().getUUID();
        ActiveCheck check = activeChecks.get(playerId);
        if (check == null || check.probe() != probe) {
            return false;
        }

        activeChecks.remove(playerId);
        check.timeout().cancel();
        probe.stop();
        return true;
    }

    private void onProbeResponse(SignProbe probe, boolean modDetected) {
        if (!isEnabled()) {
            return;
        }

        getServer().getScheduler().runTask(this, () -> {
            if (endCheck(probe) && modDetected) {
                kick(probe.player());
            }
        });
    }

    private void kick(ServerPlayer player) {
        Player bukkitPlayer = player.getBukkitEntity();
        if (bukkitPlayer.isOnline()) {
            bukkitPlayer.kick(kickMessage);
        }
    }

    private ModSignature loadSignature() {
        var resource = Objects.requireNonNull(getResource("signatures.yml"), "signatures.yml is missing.");
        try (Reader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            return ModSignature.fromConfig(YamlConfiguration.loadConfiguration(reader));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
