package tz.training.telemetry.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * NEVER trust model output. This class:
 * <ol>
 *   <li>parses the raw text as JSON (tolerating ```json fences)</li>
 *   <li>checks the schema: answer (string), serviceIds (array of strings), confidence (0..1), needsHuman (bool)</li>
 *   <li>drops service ids that are not in the catalogue (hallucination check)</li>
 *   <li>forces needsHuman=true when confidence &lt; 0.6 or no valid service remains</li>
 * </ol>
 * Anything broken -> a safe "a human will help you" response, never a 500.
 */
@Component
public class AiResponseValidator {

    public static final double MIN_CONFIDENCE = 0.6;
    private static final int MAX_ANSWER = 1500;
    private static final Logger log = LoggerFactory.getLogger(AiResponseValidator.class);

    private final ObjectMapper mapper;
    private final ServiceCatalogue catalogue;

    public AiResponseValidator(ObjectMapper mapper, ServiceCatalogue catalogue) {
        this.mapper = mapper;
        this.catalogue = catalogue;
    }

    public AssistantResponse validate(String raw) {
        JsonNode n;
        try {
            n = mapper.readTree(stripFences(raw));
        } catch (Exception e) {
            log.warn("assistant: provider output is not JSON -> handover");
            return AssistantResponse.handover();
        }
        if (n == null || !n.isObject() || !n.path("answer").isTextual() || n.path("answer").asText().isBlank()) {
            log.warn("assistant: provider output fails schema -> handover");
            return AssistantResponse.handover();
        }
        String answer = n.get("answer").asText();
        if (answer.length() > MAX_ANSWER) {
            answer = answer.substring(0, MAX_ANSWER) + "...";
        }

        List<String> valid = new ArrayList<>();
        int dropped = 0;
        JsonNode ids = n.path("serviceIds");
        if (ids.isArray()) {
            for (JsonNode id : ids) {
                if (id.isTextual() && catalogue.contains(id.asText())) {
                    if (!valid.contains(id.asText())) {
                        valid.add(id.asText());
                    }
                } else {
                    dropped++;
                }
            }
        }
        if (dropped > 0) {
            log.warn("assistant: dropped {} hallucinated/invalid service id(s)", dropped);
        }

        JsonNode c = n.path("confidence");
        double confidence = c.isNumber() ? Math.max(0.0, Math.min(1.0, c.asDouble())) : 0.0;
        boolean needsHuman = n.path("needsHuman").asBoolean(false)
                || confidence < MIN_CONFIDENCE
                || valid.isEmpty();
        return new AssistantResponse(answer, List.copyOf(valid), confidence, needsHuman);
    }

    private static String stripFences(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (s.startsWith("```")) {
            s = s.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        }
        return s;
    }
}
