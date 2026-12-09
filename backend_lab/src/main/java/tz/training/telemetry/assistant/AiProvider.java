package tz.training.telemetry.assistant;

/**
 * Anything that can answer a question: the offline {@link MockAiProvider} (default) or a real LLM
 * via {@link HttpLlmProvider}. It returns the RAW text the model produced; the caller never trusts it
 * and runs it through {@link AiResponseValidator}.
 */
public interface AiProvider {

    /**
     * @param systemPrompt rules + catalogue (built by {@link PromptBuilder})
     * @param userQuestion the citizen's question, ALREADY redacted by {@link InputGuard}
     * @return raw model output, expected to be JSON: {"answer","serviceIds","confidence","needsHuman"}
     */
    String complete(String systemPrompt, String userQuestion) throws Exception;
}
