package dev.andbix.freecamblock;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.configuration.ConfigurationSection;

record ProbeConfig(List<List<ModSignature>> signatureLines, Map<String, Component> kickMessages, String bedrockPrefix) {

    static final String DEFAULT_KICK_MESSAGE =
        "<red>The <white><mod></white> mod is not permitted on this server.<newline>Please remove it and join again.</red>";
    static final String DEFAULT_BEDROCK_PREFIX = ".";

    static final ProbeConfig EMPTY = new ProbeConfig(List.of(), Map.of(), "");

    ProbeConfig {
        signatureLines = signatureLines.stream().map(List::copyOf).toList();
        kickMessages = Map.copyOf(kickMessages);
        bedrockPrefix = bedrockPrefix == null ? "" : bedrockPrefix;
    }

    static ProbeConfig load(List<ModSignature> allSignatures, ConfigurationSection config) {
        List<ModSignature> enabled = filterEnabled(allSignatures, config);
        if (enabled.isEmpty()) {
            return EMPTY;
        }

        String kickTemplate = config.getString("kick-message");
        if (kickTemplate == null || kickTemplate.isBlank()) {
            kickTemplate = DEFAULT_KICK_MESSAGE;
        }

        Map<String, Component> messages = new HashMap<>(enabled.size());
        for (ModSignature signature : enabled) {
            messages.put(signature.id(), formatKickMessage(kickTemplate, signature.displayName()));
        }

        String bedrockPrefix = config.getString("bedrock-prefix", DEFAULT_BEDROCK_PREFIX);
        return new ProbeConfig(SignPayload.partitionLines(enabled), messages, bedrockPrefix);
    }

    boolean isEmpty() {
        return signatureLines.stream().allMatch(List::isEmpty);
    }

    boolean isBedrockPlayer(String username) {
        return !bedrockPrefix.isEmpty() && username != null && username.startsWith(bedrockPrefix);
    }

    Component kickMessage(ModSignature signature) {
        return kickMessages.get(signature.id());
    }

    static List<ModSignature> filterEnabled(List<ModSignature> signatures, ConfigurationSection config) {
        return signatures.stream()
            .filter(signature -> config.getBoolean("detection." + signature.id(), true))
            .toList();
    }

    static Component formatKickMessage(String template, String modName) {
        return MiniMessage.miniMessage().deserialize(template, Placeholder.unparsed("mod", modName));
    }
}
