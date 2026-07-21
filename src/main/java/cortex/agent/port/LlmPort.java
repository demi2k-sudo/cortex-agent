package cortex.agent.port;

import cortex.agent.domain.ConversationContext;

public interface LlmPort {
    /**
     * Sends the conversation context (history, system prompt) to the target LLM
     * and returns its text reply.
     */
    String converse(ConversationContext ctx);
}
