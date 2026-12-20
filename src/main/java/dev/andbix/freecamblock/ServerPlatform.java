package dev.andbix.freecamblock;

import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

interface ServerPlatform {

    @FunctionalInterface
    interface TaskHandle {
        void cancel();
    }

    @FunctionalInterface
    interface KickAction {
        void kick(Player player);
    }

    TaskHandle runDelayed(Player player, Runnable task, Runnable retired, long delayTicks);

    TaskHandle run(Player player, Runnable task, Runnable retired);

    boolean isRegionOwned(World world, int chunkX, int chunkZ);

    void executeAtChunk(World world, int chunkX, int chunkZ, Runnable task);

    boolean isChunkSent(Player player, int chunkX, int chunkZ);

    KickAction prepareKick(String template, String modName);

    static ServerPlatform detect(Plugin plugin, SignProtocol protocol) {
        if (hasPaperApis()) {
            return new PaperPlatform(plugin);
        }
        return new BukkitPlatform(plugin, protocol);
    }

    private static boolean hasPaperApis() {
        ClassLoader loader = ServerPlatform.class.getClassLoader();
        try {
            Class<?> component = Class.forName("net.kyori.adventure.text.Component", false, loader);
            Class.forName("net.kyori.adventure.text.minimessage.MiniMessage", false, loader);
            Player.class.getMethod("kick", component);
            Player.class.getMethod("isChunkSent", long.class);
            Player.class.getMethod("getScheduler");
            Chunk.class.getMethod("getChunkKey", int.class, int.class);
            return true;
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {
            return false;
        }
    }
}
