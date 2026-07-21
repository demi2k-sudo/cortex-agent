package cortex.agent.application.handler;

import cortex.agent.domain.IncomingMessage;

public interface MessageHandler {
    boolean canHandle(IncomingMessage msg);
    void handle(IncomingMessage msg);
}
