package dev.andbix.freecamblock;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

final class BukkitPlatform implements ServerPlatform {

    private static final Map<String, String> COLOR_CODES = Map.ofEntries(
        Map.entry("black", "§0"),
        Map.entry("dark_blue", "§1"),
        Map.entry("dark_green", "§2"),
        Map.entry("dark_aqua", "§3"),
        Map.entry("dark_red", "§4"),
        Map.entry("dark_purple", "§5"),
        Map.entry("gold", "§6"),
        Map.entry("gray", "§7"),
        Map.entry("grey", "§7"),
        Map.entry("dark_gray", "§8"),
        Map.entry("dark_grey", "§8"),
        Map.entry("blue", "§9"),
        Map.entry("green", "§a"),
        Map.entry("aqua", "§b"),
        Map.entry("red", "§c"),
        Map.entry("light_purple", "§d"),
        Map.entry("yellow", "§e"),
        Map.entry("white", "§f")
    );

    private static final Map<String, String> DECORATION_CODES = Map.ofEntries(
        Map.entry("obfuscated", "§k"),
        Map.entry("obf", "§k"),
        Map.entry("bold", "§l"),
        Map.entry("b", "§l"),
        Map.entry("strikethrough", "§m"),
        Map.entry("st", "§m"),
        Map.entry("underlined", "§n"),
        Map.entry("u", "§n"),
        Map.entry("italic", "§o"),
        Map.entry("i", "§o")
    );

    private record StyleEntry(String tag, String code, boolean isColor) {}

    private final Plugin plugin;
    private final SignProtocol protocol;

    BukkitPlatform(Plugin plugin, SignProtocol protocol) {
        this.plugin = plugin;
        this.protocol = protocol;
    }

    @Override
    public TaskHandle runDelayed(Player player, Runnable task, Runnable retired, long delayTicks) {
        BukkitTask scheduled = plugin.getServer().getScheduler().runTaskLater(plugin, task, delayTicks);
        return scheduled::cancel;
    }

    @Override
    public TaskHandle run(Player player, Runnable task, Runnable retired) {
        BukkitTask scheduled = plugin.getServer().getScheduler().runTask(plugin, task);
        return scheduled::cancel;
    }

    @Override
    public boolean isRegionOwned(World world, int chunkX, int chunkZ) {
        return plugin.getServer().isPrimaryThread();
    }

    @Override
    public void executeAtChunk(World world, int chunkX, int chunkZ, Runnable task) {
        plugin.getServer().getScheduler().runTask(plugin, task);
    }

    @Override
    public boolean isChunkSent(Player player, int chunkX, int chunkZ) {
        return protocol.isChunkSent(protocol.handle(player), chunkX, chunkZ);
    }

    @Override
    public KickAction prepareKick(String template, String modName) {
        String message = formatLegacy(template, modName);
        return player -> player.kickPlayer(message);
    }

    //MiniMessage to legacy converter.
    static String formatLegacy(String template, String modName) {
        StringBuilder out = new StringBuilder(template.length() + 16);
        Deque<StyleEntry> stack = new ArrayDeque<>();
        int index = 0;

        while (index < template.length()) {
            char ch = template.charAt(index);
            if (ch != '<') {
                out.append(ch);
                index++;
                continue;
            }

            int end = template.indexOf('>', index + 1);
            if (end < 0) {
                out.append(template, index, template.length());
                break;
            }

            String rawTag = template.substring(index + 1, end);
            String tag = rawTag.toLowerCase();

            if (tag.equals("mod")) {
                out.append(modName);
            } else if (tag.equals("newline") || tag.equals("br")) {
                out.append('\n');
            } else if (tag.equals("reset")) {
                stack.clear();
                out.append("§r");
            } else if (tag.startsWith("/")) {
                if (popTag(stack, tag.substring(1))) {
                    appendActiveStyle(out, stack);
                } else {
                    out.append('<').append(rawTag).append('>');
                }
            } else {
                String code = resolveColorCode(tag);
                if (code != null) {
                    String stackTag = tag.startsWith("color:") ? "color" : tag;
                    stack.push(new StyleEntry(stackTag, code, true));
                    out.append(code);
                } else if ((code = DECORATION_CODES.get(tag)) != null) {
                    stack.push(new StyleEntry(tag, code, false));
                    out.append(code);
                } else {
                    out.append('<').append(rawTag).append('>');
                }
            }

            index = end + 1;
        }

        return out.toString();
    }

    private static boolean popTag(Deque<StyleEntry> stack, String closingTag) {
        for (StyleEntry entry : stack) {
            if (entry.tag().equals(closingTag)) {
                stack.remove(entry);
                return true;
            }
        }
        return false;
    }

    private static void appendActiveStyle(StringBuilder out, Deque<StyleEntry> stack) {
        out.append("§r");
        String activeColor = null;
        for (StyleEntry entry : stack) {
            if (entry.isColor()) {
                activeColor = entry.code();
                break;
            }
        }
        if (activeColor != null) {
            out.append(activeColor);
        }
        for (StyleEntry entry : stack) {
            if (!entry.isColor()) {
                out.append(entry.code());
            }
        }
    }

    private static String resolveColorCode(String tag) {
        String named = COLOR_CODES.get(tag);
        if (named != null) {
            return named;
        }

        String hex = tag.startsWith("color:#") ? tag.substring(7)
            : tag.startsWith("#") ? tag.substring(1)
            : null;
        if (hex == null || hex.length() != 6) {
            return null;
        }

        StringBuilder legacy = new StringBuilder(14).append("§x");
        for (int i = 0; i < 6; i++) {
            char c = hex.charAt(i);
            if (!isHexDigit(c)) {
                return null;
            }
            legacy.append('§').append(c);
        }
        return legacy.toString();
    }

    private static boolean isHexDigit(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
    }
}
