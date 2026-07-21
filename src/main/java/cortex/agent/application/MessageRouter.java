package cortex.agent.application;

import cortex.agent.application.handler.MessageFilter;
import cortex.agent.application.handler.MessageHandler;
import cortex.agent.domain.IncomingMessage;

import java.util.List;

public final class MessageRouter {
    private final List<MessageFilter> filters;
    private final List<MessageHandler> handlers;
    private final MessageHandler fallback;

    public MessageRouter(List<MessageFilter> filters, List<MessageHandler> handlers, MessageHandler fallback) {
        this.filters = filters;
        this.handlers = handlers;
        this.fallback = fallback;
    }

    public void route(IncomingMessage msg) {
        for (MessageFilter f : filters) {
            if (!f.apply(msg)) return;
        }
        
        handlers.stream()
                .filter(h -> h.canHandle(msg))
                .findFirst()
                .orElse(fallback)
                .handle(msg);
    }
}
