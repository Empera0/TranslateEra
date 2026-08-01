package org.empera.translateera.translate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits a chat message into ordered parts so that content which must not be
 * translated — URLs, coordinates, @mentions and player names — is kept verbatim
 * and never sent to the translation provider.
 * <p>
 * This is more robust than masking with placeholder tokens: neural machine
 * translation frequently mangles or drops any placeholder (e.g. leaving a bare
 * digit that merges into nearby text). By carving the protected spans out of the
 * text entirely, protected content simply cannot be corrupted — only the
 * translatable gaps between them are translated, then everything is reassembled
 * in order.
 */
public final class ContentProtector {

    /** A contiguous piece of a message. {@code translatable=false} means keep it as-is. */
    public record Part(String text, boolean translatable) {}

    private static final Pattern URL = Pattern.compile("\\b(?:https?://|www\\.)\\S+", Pattern.CASE_INSENSITIVE);
    private static final Pattern COORDS = Pattern.compile("-?\\d+(?:\\.\\d+)?\\s+-?\\d+(?:\\.\\d+)?\\s+-?\\d+(?:\\.\\d+)?");
    private static final Pattern MENTION = Pattern.compile("@\\w+");

    private final List<Pattern> patterns = new ArrayList<>();

    public ContentProtector(boolean protectUrls, boolean protectCoords, boolean protectMentions) {
        if (protectUrls) patterns.add(URL);
        if (protectCoords) patterns.add(COORDS);
        if (protectMentions) patterns.add(MENTION);
    }

    public List<Part> split(String input) {
        return split(input, null);
    }

    /**
     * Splits {@code input} into ordered translatable / protected parts.
     *
     * @param extraPattern an optional extra pattern to protect (e.g. a compiled
     *                     alternation of online player names); may be {@code null}
     */
    public List<Part> split(String input, Pattern extraPattern) {
        List<Pattern> active = new ArrayList<>(patterns);
        if (extraPattern != null) {
            active.add(extraPattern);
        }
        if (active.isEmpty() || input.isEmpty()) {
            return List.of(new Part(input, true));
        }

        // Collect every protected span from every pattern.
        List<int[]> spans = new ArrayList<>();
        for (Pattern pattern : active) {
            Matcher m = pattern.matcher(input);
            while (m.find()) {
                if (m.end() > m.start()) {
                    spans.add(new int[]{m.start(), m.end()});
                }
            }
        }
        if (spans.isEmpty()) {
            return List.of(new Part(input, true));
        }

        // Merge overlapping spans (e.g. a name inside a URL) into protected regions.
        spans.sort(Comparator.comparingInt(a -> a[0]));
        List<int[]> merged = new ArrayList<>();
        int[] current = spans.get(0).clone();
        for (int i = 1; i < spans.size(); i++) {
            int[] span = spans.get(i);
            if (span[0] <= current[1]) {
                current[1] = Math.max(current[1], span[1]);
            } else {
                merged.add(current);
                current = span.clone();
            }
        }
        merged.add(current);

        // Walk the message, emitting translatable gaps and protected regions in order.
        List<Part> parts = new ArrayList<>();
        int pos = 0;
        for (int[] region : merged) {
            if (region[0] > pos) {
                parts.add(new Part(input.substring(pos, region[0]), true));
            }
            parts.add(new Part(input.substring(region[0], region[1]), false));
            pos = region[1];
        }
        if (pos < input.length()) {
            parts.add(new Part(input.substring(pos), true));
        }
        return parts;
    }

    /** True if any part actually needs translation (not just protected/whitespace). */
    public boolean hasTranslatable(List<Part> parts) {
        for (Part part : parts) {
            if (part.translatable() && !part.text().isBlank()) {
                return true;
            }
        }
        return false;
    }
}
