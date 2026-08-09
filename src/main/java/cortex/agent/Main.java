package cortex.agent;

import cortex.agent.adapter.telegram.TelegramGateway;
import cortex.agent.application.EventLoop;
import cortex.agent.application.MessageRouter;
import cortex.agent.application.handler.AiConversationHandler;
import cortex.agent.application.memory.ConversationMemory;
import cortex.agent.adapter.llm.AiOrchestratorGateway;
import cortex.agent.config.AgentConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public class Main {
    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        log.info("Starting Cortex Agent (The Brain)...");
        
        try {
            AgentConfig config = AgentConfig.loadFromEnv();
            
            TelegramGateway telegramGateway = new TelegramGateway(config.telegramBotToken());
            AiOrchestratorGateway llmGateway = new AiOrchestratorGateway(config.geminiApiKey(), config.mcpUrl());
            ConversationMemory memory = new ConversationMemory(config.agentMemoryTurns());
            
            MessageRouter router = new MessageRouter(
                List.of(msg -> {
                    if (msg.userId() != config.telegramAllowedUserId()) {
                        log.warn("Unauthorized access attempt from user {}", msg.userId());
                        return false;
                    }
                    return true;
                }),
                List.of(), // Specific handlers (like SystemCommandHandler) will go here later
                new AiConversationHandler(telegramGateway, llmGateway, memory) // AiConversationHandler acts as the fallback
            );

            EventLoop loop = new EventLoop(telegramGateway, router, config.agentOffsetFile());
            
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                log.info("Shutting down Agent...");
                loop.stop();
            }));

            Thread loopThread = new Thread(loop, "event-loop");
            loopThread.start();
            loopThread.join();
            
        } catch (Exception e) {
            log.error("Fatal error during startup", e);
            System.exit(1);
        }
    }
}
