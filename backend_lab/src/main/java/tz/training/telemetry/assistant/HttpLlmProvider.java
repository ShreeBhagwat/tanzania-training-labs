package tz.training.telemetry.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * STUB for a real LLM behind an OpenAI-style "chat completions" HTTP API. Enable with
 * {@code app.ai.provider=http} and the env vars:
 * <pre>
 *   AI_PROVIDER_URL   e.g. https://llm.example/v1/chat/completions
 *   AI_PROVIDER_KEY   the API key
 *   AI_PROVIDER_MODEL optional model name
 * </pre>
 * The key is read from the ENVIRONMENT ONLY - never from application.yml, never logged, and never
 * sent to the Flutter client. The phone app talks to THIS backend; only the backend talks to the LLM.
 * Request/response shapes differ per vendor - adapt {@link #complete} to yours.
 */
@Component
@ConditionalOnProperty(name = "app.ai.provider", havingValue = "http")
public class HttpLlmProvider implements AiProvider {

    private final RestClient http;
    private final String model;

    public HttpLlmProvider() {
        String url = System.getenv("AI_PROVIDER_URL");
        String key = System.getenv("AI_PROVIDER_KEY");
        if (url == null || url.isBlank() || key == null || key.isBlank()) {
            throw new IllegalStateException("app.ai.provider=http needs env vars AI_PROVIDER_URL and AI_PROVIDER_KEY");
        }
        this.model = System.getenv().getOrDefault("AI_PROVIDER_MODEL", "default");
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(Duration.ofSeconds(5));
        rf.setReadTimeout(Duration.ofSeconds(20)); // never let a slow LLM hang a citizen's request forever
        this.http = RestClient.builder()
                .baseUrl(url)
                .requestFactory(rf)
                .defaultHeader("Authorization", "Bearer " + key)
                .build();
    }

    @Override
    public String complete(String systemPrompt, String userQuestion) {
        Map<String, Object> body = Map.of(
                "model", model,
                "temperature", 0,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userQuestion)));
        JsonNode res = http.post().contentType(MediaType.APPLICATION_JSON).body(body)
                .retrieve().body(JsonNode.class);
        // OpenAI-style: choices[0].message.content holds the model's JSON text.
        return res == null ? "" : res.path("choices").path(0).path("message").path("content").asText("");
    }
}
