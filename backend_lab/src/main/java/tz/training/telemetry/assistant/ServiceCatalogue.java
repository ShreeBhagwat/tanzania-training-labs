package tz.training.telemetry.assistant;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * The list of public services the assistant may recommend (resources/catalogue.json).
 * This is the SOURCE OF TRUTH: any service id an AI returns that is not in here is a hallucination.
 */
@Component
public class ServiceCatalogue {

    public record Service(String id, String name, String swahiliName, List<String> keywords, String summary) {
    }

    private final Map<String, Service> byId = new LinkedHashMap<>();

    public ServiceCatalogue(ObjectMapper mapper) throws IOException {
        try (InputStream in = new ClassPathResource("catalogue.json").getInputStream()) {
            List<Service> list = mapper.readValue(in, new TypeReference<>() { });
            list.forEach(s -> byId.put(s.id(), s));
        }
    }

    public List<Service> all() {
        return List.copyOf(byId.values());
    }

    public boolean contains(String id) {
        return byId.containsKey(id);
    }

    public Optional<Service> find(String id) {
        return Optional.ofNullable(byId.get(id));
    }
}
