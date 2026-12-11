package dev.andbix.freecamblock;

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

record SignPayload(
    List<List<ModSignature>> signatureLines,
    String fallback,
    String separator,
    String marker
) {

    static final int SIGNATURE_LINE_COUNT = 3;
    static final int MARKER_LINE_INDEX = 3;
    static final int TOTAL_LINES = 4;

    private static final HexFormat HEX = HexFormat.of();

    SignPayload {
        if (signatureLines == null || signatureLines.size() != SIGNATURE_LINE_COUNT) {
            throw new IllegalArgumentException("Expected " + SIGNATURE_LINE_COUNT + " signature lines.");
        }
        if (fallback == null || fallback.isEmpty()) {
            throw new IllegalArgumentException("Fallback token can't be empty.");
        }
        if (separator == null || separator.isEmpty()) {
            throw new IllegalArgumentException("Separator token can't be empty.");
        }
        if (marker == null || marker.isEmpty()) {
            throw new IllegalArgumentException("Marker token can't be empty.");
        }
        signatureLines = signatureLines.stream().map(List::copyOf).toList();
    }

    static SignPayload create(List<List<ModSignature>> signatureLines) {
        return new SignPayload(
            signatureLines,
            randomHexInt(),
            "|" + randomHexInt() + "|",
            randomHexLong()
        );
    }

    static List<List<ModSignature>> partitionLines(List<ModSignature> signatures) {
        int total = signatures.size();
        int base = total / SIGNATURE_LINE_COUNT;
        int extra = total % SIGNATURE_LINE_COUNT;

        List<List<ModSignature>> lines = new ArrayList<>(SIGNATURE_LINE_COUNT);
        int offset = 0;
        for (int i = 0; i < SIGNATURE_LINE_COUNT; i++) {
            int count = base + (i < extra ? 1 : 0);
            lines.add(count == 0 ? List.of() : List.copyOf(signatures.subList(offset, offset + count)));
            offset += count;
        }
        return List.copyOf(lines);
    }

    List<Component> buildSignLines() {
        List<Component> lines = new ArrayList<>(TOTAL_LINES);
        for (List<ModSignature> group : signatureLines) {
            if (group.isEmpty()) {
                lines.add(Component.empty());
                continue;
            }

            MutableComponent line = Component.translatableWithFallback(
                group.getFirst().translationKey(),
                fallback
            );
            for (int i = 1; i < group.size(); i++) {
                line.append(separator);
                line.append(Component.translatableWithFallback(group.get(i).translationKey(), fallback));
            }
            lines.add(line);
        }
        lines.add(Component.literal(marker));
        return List.copyOf(lines);
    }

    ModSignature matchResponse(List<String> lines) {
        if (lines == null || lines.size() != TOTAL_LINES || !marker.equals(lines.get(MARKER_LINE_INDEX))) {
            return null;
        }

        for (int lineIndex = 0; lineIndex < signatureLines.size(); lineIndex++) {
            List<ModSignature> group = signatureLines.get(lineIndex);
            if (group.isEmpty()) {
                continue;
            }

            ModSignature matched = matchGroup(group, lines.get(lineIndex));
            if (matched != null) {
                return matched;
            }
        }
        return null;
    }

    private ModSignature matchGroup(List<ModSignature> group, String line) {
        if (line == null) {
            return null;
        }
        if (group.size() == 1) {
            ModSignature signature = group.getFirst();
            return signature.isTranslation(line) ? signature : null;
        }

        int expectedCount = group.size();
        int sepLength = separator.length();
        int start = 0;
        ModSignature matched = null;

        for (int i = 0; i < expectedCount; i++) {
            int sepIndex = line.indexOf(separator, start);
            boolean isLast = i == expectedCount - 1;
            if (isLast ? sepIndex >= 0 : sepIndex < 0) {
                return null;
            }

            String segment = isLast ? line.substring(start) : line.substring(start, sepIndex);
            if (matched == null && group.get(i).isTranslation(segment)) {
                matched = group.get(i);
            }
            start = sepIndex + sepLength;
        }
        return matched;
    }

    private static String randomHexInt() {
        return HEX.toHexDigits(ThreadLocalRandom.current().nextInt());
    }

    private static String randomHexLong() {
        return HEX.toHexDigits(ThreadLocalRandom.current().nextLong());
    }
}
