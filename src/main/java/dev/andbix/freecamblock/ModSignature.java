package dev.andbix.freecamblock;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;

public record ModSignature(String id, String displayName, String translationKey, Set<String> translations) {

    public ModSignature {
        requireNonBlank(id, "Signature id must not be blank.");
        requireNonBlank(displayName, "Missing name for signature " + id);
        requireNonBlank(translationKey, "Missing translation key for signature " + id);
        translations = Set.copyOf(Objects.requireNonNull(translations, "Signature " + id + " has no translations."));
        if (translations.isEmpty()) {
            throw new IllegalArgumentException("Signature " + id + " has no translations.");
        }
    }

    public static List<ModSignature> loadAll(ConfigurationSection config) {
        List<ModSignature> signatures = new ArrayList<>();
        for (String id : config.getKeys(false)) {
            ConfigurationSection section = config.getConfigurationSection(id);
            if (section != null) {
                signatures.add(fromSection(id, section));
            }
        }
        return List.copyOf(signatures);
    }

    public static ModSignature fromSection(String id, ConfigurationSection section) {
        String displayName = section.getString("name");
        String translationKey = section.getString("translation-key");
        Set<String> translations = Set.copyOf(section.getStringList("translations"));
        return new ModSignature(id, displayName, translationKey, translations);
    }

    public boolean isTranslation(String text) {
        return text != null && translations.contains(text);
    }

    private static void requireNonBlank(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }
}
