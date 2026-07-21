package cortex.agent.domain;

import java.time.Instant;

public record IncomingMessage(
    long chatId,
    long userId,
    String text,
    long messageId,
    long updateId,
    Instant timestamp
) {}
