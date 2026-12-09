package tz.training.telemetry.assistant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** POST /api/assistant/ask {"question":"Nataka cheti cha kuzaliwa"} - any logged-in role. */
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    private final AssistantService service;

    public AssistantController(AssistantService service) {
        this.service = service;
    }

    public record AskRequest(@NotBlank @Size(max = InputGuard.MAX_LENGTH) String question) {
    }

    // TODO(trainee): Exercise 3 - rate limit this endpoint (LLM calls cost money and can be abused):
    //  e.g. max 10 questions per user per minute -> 429 Too Many Requests with a problem+json body.
    //  Hint: a ConcurrentHashMap<String, Deque<Instant>> keyed by auth.getName() is enough for a lab;
    //  Bucket4j or an API gateway in production.
    @PostMapping("/ask")
    public AssistantResponse ask(@Valid @RequestBody AskRequest req) {
        return service.ask(req.question());
    }
}
