package dev.andbix.freecamblock;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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

public final class FreecamBlock extends JavaPlugin implements Listener {

    private static final long TIMEOUT_TICKS = 10 * 20;

    private record ActiveCheck(SignProbe probe, ScheduledTask timeout) {}

    private final Map<UUID, ActiveCheck> activeChecks = new ConcurrentHashMap<>();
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

    private void startCheck(Player bukkitPlayer) {
        cancelCheck(bukkitPlayer);

        ServerPlayer player = ((CraftPlayer) bukkitPlayer).getHandle();
        BlockPos signPos = player.blockPosition().below(2);
        if (player.level().isOutsideBuildHeight(signPos)) {
            return;
        }

        SignProbe probe = new SignProbe(player, signPos, signature, this::onProbeResponse);
        ScheduledTask timeout = bukkitPlayer.getScheduler().runDelayed(
            this,
            task -> endCheck(probe, true),
            () -> endCheck(probe, false),
            TIMEOUT_TICKS
        );
        if (timeout == null) {
            return;
        }

        activeChecks.put(bukkitPlayer.getUniqueId(), new ActiveCheck(probe, timeout));
        if (!probe.attach()) {
            endCheck(probe, false);
        }
    }

    private void cancelCheck(Player player) {
        ActiveCheck check = activeChecks.get(player.getUniqueId());
        if (check != null) {
            endCheck(check.probe(), false);
        }
    }

    private boolean endCheck(SignProbe probe, boolean restore) {
        UUID playerId = probe.player().getUUID();
        ActiveCheck check = activeChecks.get(playerId);
        if (check == null || check.probe() != probe || !activeChecks.remove(playerId, check)) {
            return false;
        }

        check.timeout().cancel();
        stopProbe(probe, restore);
        return true;
    }

    private void stopProbe(SignProbe probe, boolean restore) {
        if (!restore) {
            probe.stop();
        } else if (getServer().isOwnedByCurrentRegion(probe.world(), probe.chunkX(), probe.chunkZ())) {
            probe.stopAndRestore();
        } else if (isEnabled()) {
            probe.stopAndScheduleRestore(() -> scheduleRestore(probe));
        } else {
            probe.stop();
        }
    }

    private void scheduleRestore(SignProbe probe) {
        if (!isEnabled()) {
            return;
        }

        getServer().getRegionScheduler().execute(
            this,
            probe.world(),
            probe.chunkX(),
            probe.chunkZ(),
            probe::restore
        );
    }

    private void onProbeResponse(SignProbe probe, boolean modDetected) {
        if (!isEnabled()) {
            return;
        }

        Player bukkitPlayer = probe.player().getBukkitEntity();
        ScheduledTask task = bukkitPlayer.getScheduler().run(
            this,
            ignored -> {
                if (endCheck(probe, true) && modDetected) {
                    kick(bukkitPlayer);
                }
            },
            () -> endCheck(probe, false)
        );
        if (task == null) {
            endCheck(probe, false);
        }
    }

    private void kick(Player player) {
        if (player.isOnline()) {
            player.kick(kickMessage);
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
