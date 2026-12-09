package tz.training.telemetry.assistant;

import java.util.List;

/** What the Flutter app receives from POST /api/assistant/ask. */
public record AssistantResponse(String answer, List<String> serviceIds, double confidence, boolean needsHuman) {

    public static final String HANDOVER_ANSWER =
            "Tafadhali subiri, mhudumu atakusaidia. / Please wait, a staff member will help you.";

    public static AssistantResponse handover() {
        return new AssistantResponse(HANDOVER_ANSWER, List.of(), 0.0, true);
    }
}
