package cortex.agent.application.handler;

import cortex.agent.domain.IncomingMessage;
import cortex.agent.domain.OutgoingMessage;
import cortex.agent.port.ChatPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AiConversationHandler implements MessageHandler {
    private static final Logger log = LoggerFactory.getLogger(AiConversationHandler.class);
    private final ChatPort chatPort;

    public AiConversationHandler(ChatPort chatPort) {
        this.chatPort = chatPort;
    }

    @Override
    public boolean canHandle(IncomingMessage msg) {
        // As the fallback handler, it handles any message not caught by SystemCommandHandler
        return true; 
    }

    @Override
    public void handle(IncomingMessage msg) {
        // TODO: In Phase 2, this will send the message to the LLM (LangChain4j) 
        // and handle tool executions. For dev purposes, we just echo it back.
        log.info("AiConversationHandler received message for chat {}: {}", msg.chatId(), msg.text());
        chatPort.sendTyping(msg.chatId());
        
        // Simulating processing time
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        chatPort.send(new OutgoingMessage(msg.chatId(), "Echo (Dev Mode): " + msg.text(), msg.messageId()));
    }
}
