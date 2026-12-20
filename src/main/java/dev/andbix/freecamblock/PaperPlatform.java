package dev.andbix.freecamblock;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class PaperPlatform implements ServerPlatform {

    private final Plugin plugin;

    PaperPlatform(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public TaskHandle runDelayed(Player player, Runnable task, Runnable retired, long delayTicks) {
        ScheduledTask scheduled = player.getScheduler().runDelayed(
            plugin,
            ignored -> task.run(),
            retired,
            delayTicks
        );
        return scheduled == null ? null : scheduled::cancel;
    }

    @Override
    public TaskHandle run(Player player, Runnable task, Runnable retired) {
        ScheduledTask scheduled = player.getScheduler().run(
            plugin,
            ignored -> task.run(),
            retired
        );
        return scheduled == null ? null : scheduled::cancel;
    }

    @Override
    public boolean isRegionOwned(World world, int chunkX, int chunkZ) {
        return plugin.getServer().isOwnedByCurrentRegion(world, chunkX, chunkZ);
    }

    @Override
    public void executeAtChunk(World world, int chunkX, int chunkZ, Runnable task) {
        plugin.getServer().getRegionScheduler().execute(plugin, world, chunkX, chunkZ, task);
    }

    @Override
    public boolean isChunkSent(Player player, int chunkX, int chunkZ) {
        return player.isChunkSent(Chunk.getChunkKey(chunkX, chunkZ));
    }

    @Override
    public KickAction prepareKick(String template, String modName) {
        Component message = MiniMessage.miniMessage().deserialize(template, Placeholder.unparsed("mod", modName));
        return player -> player.kick(message);
    }
}
