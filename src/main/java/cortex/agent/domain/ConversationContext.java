package cortex.agent.domain;

import java.util.List;

public record ConversationContext(
    long chatId,
    long userId,
    LlmTarget target,
    List<ConversationTurn> history,
    String systemPrompt
) {
    public ConversationContext with(LlmTarget newTarget) {
        return new ConversationContext(chatId, userId, newTarget, history, systemPrompt);
    }
}
