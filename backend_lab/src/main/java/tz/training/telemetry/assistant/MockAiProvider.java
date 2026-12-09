package tz.training.telemetry.assistant;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Offline "AI": scores each catalogue service by the keywords that appear in the question.
 * Deterministic, free, works with no internet - perfect for a classroom. Its output goes through
 * exactly the same validator as a real LLM's, so swapping providers changes nothing downstream.
 */
@Component
@ConditionalOnProperty(name = "app.ai.provider", havingValue = "mock", matchIfMissing = true)
public class MockAiProvider implements AiProvider {

    private final ServiceCatalogue catalogue;
    private final ObjectMapper mapper;

    public MockAiProvider(ServiceCatalogue catalogue, ObjectMapper mapper) {
        this.catalogue = catalogue;
        this.mapper = mapper;
    }

    @Override
    public String complete(String systemPrompt, String userQuestion) throws Exception {
        String q = userQuestion.toLowerCase(Locale.ROOT);
        Map<ServiceCatalogue.Service, Integer> scores = new LinkedHashMap<>();
        for (ServiceCatalogue.Service s : catalogue.all()) {
            // A multi-word phrase ("bomba limepasuka") is more specific than one word ("maji"),
            // so each matching keyword scores its number of words.
            int score = s.keywords().stream()
                    .filter(k -> q.contains(k.toLowerCase(Locale.ROOT)))
                    .mapToInt(k -> k.trim().split("\\s+").length)
                    .sum();
            if (score > 0) {
                scores.put(s, score);
            }
        }
        List<ServiceCatalogue.Service> top = scores.entrySet().stream()
                .sorted(Map.Entry.<ServiceCatalogue.Service, Integer>comparingByValue(Comparator.reverseOrder()))
                .limit(3).map(Map.Entry::getKey).toList();
        int best = top.isEmpty() ? 0 : scores.get(top.get(0));
        double confidence = best >= 2 ? 0.9 : best == 1 ? 0.7 : 0.2;

        String answer = top.isEmpty()
                ? "Samahani, sijaelewa huduma unayohitaji. / Sorry, I could not match your question to a service."
                : "Huduma inayofaa / Suggested service: " + top.get(0).name() + " (" + top.get(0).swahiliName()
                        + "). " + top.get(0).summary();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("answer", answer);
        out.put("serviceIds", top.stream().map(ServiceCatalogue.Service::id).toList());
        out.put("confidence", confidence);
        out.put("needsHuman", top.isEmpty());
        return mapper.writeValueAsString(out);
    }
}
