package cortex.agent.application.scheduler;

import cortex.agent.domain.ConversationContext;
import cortex.agent.domain.ConversationTurn;
import cortex.agent.domain.LlmTarget;
import cortex.agent.domain.OutgoingMessage;
import cortex.agent.domain.ScheduledEvent;
import cortex.agent.port.ChatPort;
import cortex.agent.port.LlmPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Runs daily at 8 AM to create scheduled tasks (Bible, Gym) for the day.
 * Uses the LLM to orchestrate fetching notes, summarizing, and creating the task.
 */
public class DailyTaskCreator {
    private static final Logger log = LoggerFactory.getLogger(DailyTaskCreator.class);
    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final LlmPort llmPort;
    private final ChatPort chatPort;
    private final long telegramUserId;
    private final ZoneId timezone;

    public DailyTaskCreator(LlmPort llmPort, ChatPort chatPort, long telegramUserId, ZoneId timezone) {
        this.llmPort = llmPort;
        this.chatPort = chatPort;
        this.telegramUserId = telegramUserId;
        this.timezone = timezone;
    }

    public void createDailyTasks(List<ScheduledEvent> events) {
        LocalDate today = LocalDate.now(timezone);
        
        log.info("Starting daily task creation for {}", today);

        for (ScheduledEvent event : events) {
            try {
                processEvent(event, today);
            } catch (Exception e) {
                log.error("Failed to create daily task for {}", event.name(), e);
                chatPort.send(new OutgoingMessage(telegramUserId, "⚠️ Failed to create scheduled task: " + event.taskTitle(), null));
            }
        }
    }

    private void processEvent(ScheduledEvent event, LocalDate today) {
        LocalDateTime dueAt = today.atTime(event.dueHour(), event.dueMinute());
        String dueAtIso = dueAt.format(ISO_FORMATTER);
        String taskTitle = event.taskTitle() + " — " + today;
        
        String systemPrompt = String.format(
            "You are the Cortex Task Scheduler. You must create a daily recurring task for the user.\n" +
            "Steps:\n" +
            "1. Use the list_notes tool to find notes from yesterday about '%s'.\n" +
            "2. Read the notes and generate a short 1-3 sentence summary.\n" +
            "3. If no notes are found from yesterday, your summary should be: 'Previous day was skipped.'\n" +
            "4. Use the create_task tool to create the task.\n" +
            "   - title: '%s'\n" +
            "   - description: <your summary from step 2>\n" +
            "   - dueBefore: '%s'\n" +
            "   - telegramUserId: %d\n" +
            "5. After successfully creating the task, reply to the user with a confirmation message that includes the summary.",
            event.noteSearchTerm(), taskTitle, dueAtIso, telegramUserId
        );

        ConversationContext ctx = new ConversationContext(
                telegramUserId,
                telegramUserId,
                LlmTarget.NVIDIA_GPT_OSS,
                List.of(new ConversationTurn("USER", "Please create my daily " + event.taskTitle() + " task.", java.time.Instant.now())),
                systemPrompt
        );

        log.info("Asking LLM to process daily event: {}", event.name());
        String response = llmPort.converse(ctx);
        
        log.info("LLM response for {}: {}", event.name(), response);
        chatPort.send(new OutgoingMessage(telegramUserId, "✅ " + response, null));
    }
}
