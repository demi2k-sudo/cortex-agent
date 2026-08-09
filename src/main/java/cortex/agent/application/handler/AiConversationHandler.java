package cortex.agent.application.handler;

import cortex.agent.config.AgentConfig;
import cortex.agent.domain.ConversationContext;
import cortex.agent.domain.ConversationTurn;
import cortex.agent.domain.IncomingMessage;
import cortex.agent.domain.LlmTarget;
import cortex.agent.domain.OutgoingMessage;
import cortex.agent.port.ChatPort;
import cortex.agent.port.LlmPort;
import cortex.agent.application.memory.ConversationMemory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

public class AiConversationHandler implements MessageHandler {
    private static final Logger log = LoggerFactory.getLogger(AiConversationHandler.class);
    private final ChatPort chatPort;
    private final LlmPort llmPort;
    private final ConversationMemory memory;

    public AiConversationHandler(ChatPort chatPort, LlmPort llmPort, ConversationMemory memory) {
        this.chatPort = chatPort;
        this.llmPort = llmPort;
        this.memory = memory;
    }

    @Override
    public boolean canHandle(IncomingMessage msg) {
        // As the fallback handler, it handles any message not caught by SystemCommandHandler
        return true; 
    }

    @Override
    public void handle(IncomingMessage msg) {
        log.info("Processing message for chat {}: {}", msg.chatId(), msg.text());
        chatPort.sendTyping(msg.chatId());
        
        // 1. Save user's message to memory
        memory.addTurn(msg.chatId(), new ConversationTurn("USER", msg.text(), Instant.now()));

        // 2. Build the context for the LLM
        ConversationContext ctx = new ConversationContext(
            msg.chatId(),
            msg.userId(),
            LlmTarget.NVIDIA_GPT_OSS, // Primary LLM — NVIDIA GPT-OSS-120B
            memory.getHistory(msg.chatId()),
            "You are Cortex, a highly capable AI assistant. You are currently serving a telegram user with the ID : " + AgentConfig.loadFromEnv().telegramAllowedUserId() // System prompt
        );

        // 3. Ask the LLM
        String replyText;
        try {
            replyText = llmPort.converse(ctx);
        } catch (Exception e) {
            log.error("LLM failure", e);
            replyText = "Sorry, my brain (the LLM) is currently unreachable.";
        }

        // 4. Save the agent's reply to memory
        memory.addTurn(msg.chatId(), new ConversationTurn("AGENT", replyText, Instant.now()));
        
        // 5. Send reply to Telegram
        chatPort.send(new OutgoingMessage(msg.chatId(), replyText, msg.messageId()));
    }
}
