package dev.andbix.freecamblock;

import java.util.List;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;

public record ModSignature(String translationKey, Set<String> translations) {

    public static ModSignature fromConfig(ConfigurationSection config) {
        return new ModSignature(
            config.getString("translation-key"),
            Set.copyOf(config.getStringList("translations"))
        );
    }

    public boolean isTranslation(String text) {
        return translations.contains(text);
    }

    public boolean matchesSignResponse(List<String> lines, String marker) {
        return lines.size() >= 2 && marker.equals(lines.get(1)) && isTranslation(lines.get(0));
    }
}
