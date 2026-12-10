package dev.andbix.freecamblock;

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
}
