package tz.training.telemetry.assistant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Smart Service Assistant gateway: guard -> provider -> validator.
 * Logging rule: we log sizes and flags ONLY, never the question or the answer (they may contain
 * personal data even after redaction).
 */
@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);

    private final InputGuard guard;
    private final AiProvider provider;
    private final PromptBuilder prompts;
    private final AiResponseValidator validator;

    public AssistantService(InputGuard guard, AiProvider provider, PromptBuilder prompts, AiResponseValidator validator) {
        this.guard = guard;
        this.provider = provider;
        this.prompts = prompts;
        this.validator = validator;
    }

    public AssistantResponse ask(String question) {
        InputGuard.Result g = guard.inspect(question);
        if (g.injectionSuspected()) {
            log.info("assistant.ask len={} redactions={} injection=true -> handover", question.length(), g.redactions());
            return AssistantResponse.handover(); // do not even call the provider
        }
        AssistantResponse res;
        try {
            res = validator.validate(provider.complete(prompts.systemPrompt(), g.redacted()));
        } catch (Exception e) {
            log.warn("assistant provider failed: {}", e.getClass().getSimpleName()); // no message: may echo input
            res = AssistantResponse.handover();
        }
        log.info("assistant.ask len={} redactions={} services={} confidence={} needsHuman={}",
                question.length(), g.redactions(), res.serviceIds().size(), res.confidence(), res.needsHuman());
        return res;
    }
}
