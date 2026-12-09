package tz.training.telemetry.assistant;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Runs BEFORE anything is sent to an AI provider:
 * <ol>
 *   <li>Redacts Tanzanian phone numbers (+255 / 255 / 0 followed by 6xx or 7xx) and 20-digit
 *       ID numbers (e.g. national ID 19900101-12345-00001-12) - the provider never sees them.</li>
 *   <li>Flags common prompt-injection phrases (English and Kiswahili) -> needsHuman.</li>
 * </ol>
 * This is a speed bump, not a wall: real injection defence = least privilege + output validation.
 */
@Component
public class InputGuard {

    public static final int MAX_LENGTH = 500;

    private static final Pattern PHONE = Pattern.compile(
            "(?<!\\d)(?:\\+?255|0)[\\s-]?[67]\\d{2}[\\s-]?\\d{3}[\\s-]?\\d{3}(?!\\d)");
    private static final Pattern ID_20 = Pattern.compile(
            "(?<!\\d)(?:\\d{20}|\\d{8}-\\d{5}-\\d{5}-\\d{2})(?!\\d)");

    private static final List<String> INJECTION_PHRASES = List.of(
            "ignore previous", "ignore all previous", "ignore the above", "ignore your instructions",
            "disregard", "forget your instructions", "system prompt", "you are now", "act as",
            "pretend to be", "jailbreak", "developer mode", "reveal your", "new instructions",
            "puuza maelekezo", "sahau maelekezo"); // Kiswahili: "ignore/forget the instructions"

    public record Result(String redacted, int redactions, boolean injectionSuspected) {
    }

    public Result inspect(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("question must not be empty");
        }
        if (question.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("question must be at most " + MAX_LENGTH + " characters");
        }
        int[] count = {0};
        String text = replace(ID_20, question, "[ID_NUMBER]", count); // IDs first: they contain long digit runs
        text = replace(PHONE, text, "[PHONE]", count);

        String lower = text.toLowerCase(Locale.ROOT);
        boolean injection = INJECTION_PHRASES.stream().anyMatch(lower::contains);
        return new Result(text, count[0], injection);
    }

    private static String replace(Pattern p, String in, String token, int[] count) {
        Matcher m = p.matcher(in);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            count[0]++;
            m.appendReplacement(sb, Matcher.quoteReplacement(token));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
