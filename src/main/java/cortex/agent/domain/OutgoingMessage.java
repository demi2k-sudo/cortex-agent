package cortex.agent.domain;

public record OutgoingMessage(
    long chatId,
    String text,
    Long replyToId
) {}
