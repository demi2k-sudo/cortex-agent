package cortex.agent.domain;

import java.time.Instant;

public record ConversationTurn(
    String role,
    String content,
    Instant timestamp
) {}
