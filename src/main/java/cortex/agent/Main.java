package cortex.agent;

import cortex.agent.adapter.telegram.TelegramGateway;
import cortex.agent.application.EventLoop;
import cortex.agent.application.MessageRouter;
import cortex.agent.application.handler.AiConversationHandler;
import cortex.agent.application.memory.ConversationMemory;
import cortex.agent.adapter.llm.AiOrchestratorGateway;
import cortex.agent.adapter.llm.NvidiaGateway;
import cortex.agent.application.scheduler.DailyTaskCreator;
import cortex.agent.application.scheduler.ReminderService;
import cortex.agent.application.scheduler.SchedulerEngine;
import cortex.agent.config.AgentConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.ZoneId;
import java.util.List;

public class Main {
    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        log.info("Starting Cortex Agent (The Brain)...");
        
        try {
            AgentConfig config = AgentConfig.loadFromEnv();
            
            TelegramGateway telegramGateway = new TelegramGateway(config.telegramBotToken());

            // Primary LLM: NVIDIA GPT-OSS-20B (higher rate limits)
            NvidiaGateway nvidiaGateway = new NvidiaGateway(
                config.nvidiaApiKey(), "openai/gpt-oss-20b", config.mcpUrl()
            );
            
            // Fallback LLM: Gemini Flash (kept for future routing)
            AiOrchestratorGateway geminiGateway = new AiOrchestratorGateway(
                config.geminiApiKey(), config.mcpUrl()
            );
            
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
                new AiConversationHandler(telegramGateway, nvidiaGateway, memory) // Using NVIDIA as primary LLM
            );

            EventLoop loop = new EventLoop(telegramGateway, router, config.agentOffsetFile());
            
            // Scheduler Subsystem
            SchedulerEngine scheduler = null;
            if (config.schedulerEnabled()) {
                ZoneId timezone = ZoneId.of(config.schedulerTimezone());
                
                DailyTaskCreator taskCreator = new DailyTaskCreator(
                    nvidiaGateway, telegramGateway, config.telegramAllowedUserId(), timezone);
                
                ReminderService reminderService = new ReminderService(
                    nvidiaGateway, telegramGateway, config.telegramAllowedUserId(), timezone);
                    
                scheduler = new SchedulerEngine(taskCreator, reminderService, timezone, config.dailyTaskHour());
            }

            final SchedulerEngine finalScheduler = scheduler;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                log.info("Shutting down Agent...");
                loop.stop();
                if (finalScheduler != null) {
                    finalScheduler.stop();
                }
            }));

            if (scheduler != null) {
                Thread schedulerThread = new Thread(scheduler, "scheduler-engine");
                schedulerThread.start();
            }

            Thread loopThread = new Thread(loop, "event-loop");
            loopThread.start();
            loopThread.join();
            
        } catch (Exception e) {
            log.error("Fatal error during startup", e);
            System.exit(1);
        }
    }
}
