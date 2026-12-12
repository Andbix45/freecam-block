package dev.andbix.freecamblock;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Chunk;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.Plugin;

final class ProbeManager implements Listener {

    private static final long TIMEOUT_TICKS = 10 * 20L;

    private record ActiveCheck(SignProbe probe, ScheduledTask timeout) {}

    private final Plugin plugin;
    private final ProbeConfig config;
    private final SignProtocol protocol;
    private final Map<UUID, ActiveCheck> activeChecks = new ConcurrentHashMap<>();

    ProbeManager(Plugin plugin, ProbeConfig config, SignProtocol protocol) {
        this.plugin = plugin;
        this.config = config;
        this.protocol = protocol;
    }

    void shutdown() {
        for (ActiveCheck check : List.copyOf(activeChecks.values())) {
            endCheck(check.probe(), true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        startCheck(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancelCheck(event.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        cancelCheck(event.getPlayer());
    }

    private void startCheck(Player player) {
        if (config.isBedrockPlayer(player.getName())) {
            return;
        }

        cancelCheck(player);

        SignProbe probe = new SignProbe(player, config.signatureLines(), protocol, this::onProbeResponse);
        ScheduledTask timeout = player.getScheduler().runDelayed(
            plugin,
            task -> endCheck(probe, true),
            () -> endCheck(probe, false),
            TIMEOUT_TICKS
        );
        if (timeout == null) {
            return;
        }

        activeChecks.put(player.getUniqueId(), new ActiveCheck(probe, timeout));
        if (!probe.attach()) {
            endCheck(probe, false);
            return;
        }

        if (player.isChunkSent(Chunk.getChunkKey(probe.chunkX(), probe.chunkZ()))) {
            probe.sendIfPending();
        }
    }

    private void cancelCheck(Player player) {
        ActiveCheck check = activeChecks.get(player.getUniqueId());
        if (check != null) {
            endCheck(check.probe(), false);
        }
    }

    private boolean endCheck(SignProbe probe, boolean restore) {
        UUID playerId = probe.bukkitPlayer().getUniqueId();
        ActiveCheck check = activeChecks.get(playerId);
        if (check == null || check.probe() != probe || !activeChecks.remove(playerId, check)) {
            return false;
        }

        check.timeout().cancel();
        stopProbe(probe, restore);
        return true;
    }

    // folia compatible
    private void stopProbe(SignProbe probe, boolean restore) {
        if (!restore) {
            probe.stop();
        } else if (plugin.getServer().isOwnedByCurrentRegion(probe.world(), probe.chunkX(), probe.chunkZ())) {
            probe.stopAndRestore();
        } else if (plugin.isEnabled()) {
            probe.stopAndScheduleRestore(() -> scheduleRestore(probe));
        } else {
            probe.stop();
        }
    }

    private void scheduleRestore(SignProbe probe) {
        if (!plugin.isEnabled()) {
            return;
        }

        try {
            plugin.getServer().getRegionScheduler().execute(
                plugin,
                probe.world(),
                probe.chunkX(),
                probe.chunkZ(),
                probe::restore
            );
        } catch (IllegalPluginAccessException ignored) {
            
        }
    }

    private void onProbeResponse(SignProbe probe, ModSignature detectedMod) {
        if (!plugin.isEnabled()) {
            endCheck(probe, false);
            return;
        }

        Player player = probe.bukkitPlayer();
        boolean detected = detectedMod != null;
        try {
            ScheduledTask task = player.getScheduler().run(
                plugin,
                ignored -> {
                    if (endCheck(probe, !detected) && detected) {
                        kick(player, detectedMod);
                    }
                },
                () -> endCheck(probe, false)
            );
            if (task == null) {
                endCheck(probe, false);
            }
        } catch (IllegalPluginAccessException ignored) {
            endCheck(probe, false);
        }
    }

    private void kick(Player player, ModSignature detectedMod) {
        if (player.isOnline()) {
            Component message = config.kickMessage(detectedMod);
            if (message != null) {
                player.kick(message);
            }
        }
    }
}
