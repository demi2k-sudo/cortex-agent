package cortex.agent.application.scheduler;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import cortex.agent.domain.ConversationContext;
import cortex.agent.domain.ConversationTurn;
import cortex.agent.domain.LlmTarget;
import cortex.agent.domain.OutgoingMessage;
import cortex.agent.domain.ReminderState;
import cortex.agent.port.ChatPort;
import cortex.agent.port.LlmPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runs every minute to check for tasks approaching their due time
 * and sends reminders via Telegram.
 */
public class ReminderService {
    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);
    private static final JsonFactory JSON_FACTORY = new JsonFactory();

    private final LlmPort llmPort;
    private final ChatPort chatPort;
    private final long telegramUserId;
    private final ZoneId timezone;
    private final Map<String, ReminderState> reminderStates = new ConcurrentHashMap<>();

    // We remind at these minute thresholds before due
    private static final int[] THRESHOLDS = {30, 15, 5, 0};

    public ReminderService(LlmPort llmPort, ChatPort chatPort, long telegramUserId, ZoneId timezone) {
        this.llmPort = llmPort;
        this.chatPort = chatPort;
        this.telegramUserId = telegramUserId;
        this.timezone = timezone;
    }

    public void checkAndSendReminders() {
        LocalDateTime now = LocalDateTime.now(timezone);
        LocalDate today = now.toLocalDate();

        String systemPrompt = String.format(
            "You are the Cortex Reminder Service.\n" +
            "Your job is to use the list_tasks tool to fetch all tasks for user %d that have a 'due_at' time and status='TODO'.\n" +
            "Return the data as a strict JSON array of objects, with NO markdown formatting or backticks.\n" +
            "Format:\n" +
            "[\n" +
            "  {\n" +
            "    \"taskKey\": \"DESK-1\",\n" +
            "    \"title\": \"Example Task\",\n" +
            "    \"description\": \"Task description\",\n" +
            "    \"dueAt\": \"2023-10-25T14:30:00\"\n" +
            "  }\n" +
            "]\n" +
            "If no tasks have due dates, return an empty array []. DO NOT include any text outside the JSON array.",
            telegramUserId
        );

        ConversationContext ctx = new ConversationContext(
                telegramUserId,
                telegramUserId,
                LlmTarget.NVIDIA_GPT_OSS,
                List.of(new ConversationTurn("USER", "Fetch my pending tasks with due dates and return them in JSON format.", Instant.now())),
                systemPrompt
        );

        String jsonResponse;
        try {
            jsonResponse = llmPort.converse(ctx).trim();
            if (jsonResponse.startsWith("```json")) {
                jsonResponse = jsonResponse.substring(7);
                if (jsonResponse.endsWith("```")) {
                    jsonResponse = jsonResponse.substring(0, jsonResponse.length() - 3);
                }
            }
            jsonResponse = jsonResponse.trim();
        } catch (Exception e) {
            log.error("Failed to fetch tasks for reminders via LLM", e);
            return;
        }

        List<TaskStub> tasks = parseTasks(jsonResponse);
        for (TaskStub task : tasks) {
            if (task.dueAt == null) continue;

            Duration untilDue = Duration.between(now, task.dueAt);
            long minutesUntilDue = untilDue.toMinutes();

            String taskKey = task.taskKey;
            ReminderState state = reminderStates.computeIfAbsent(taskKey, k -> new ReminderState(k, today));

            // Clean up old states if the date changed
            if (!state.date().equals(today)) {
                reminderStates.put(taskKey, new ReminderState(taskKey, today));
                state = reminderStates.get(taskKey);
            }

            if (minutesUntilDue > 0 && minutesUntilDue <= 30) {
                // Check pre-due thresholds
                for (int threshold : THRESHOLDS) {
                    if (minutesUntilDue <= threshold) {
                        if (state.markSent(threshold)) {
                            sendPreDueReminder(task, threshold);
                        }
                    }
                }
            } else if (minutesUntilDue <= 0) {
                // Due time reached
                if (state.markSent(0)) {
                    sendPreDueReminder(task, 0);
                }

                // Hourly overdue reminders
                long minutesOverdue = -minutesUntilDue;
                if (minutesOverdue > 0 && minutesOverdue % 60 == 0) {
                    Instant lastRem = state.lastOverdueReminder();
                    // only send once per hour by checking if we already sent one recently
                    if (lastRem == null || Duration.between(lastRem, Instant.now()).toMinutes() >= 55) {
                        sendOverdueReminder(task, minutesOverdue / 60);
                        state.setLastOverdueReminder(Instant.now());
                    }
                }
            }
        }
    }

    private void sendPreDueReminder(TaskStub task, int minutesBefore) {
        String timeText = minutesBefore == 0 ? "NOW" : "in " + minutesBefore + " minutes";
        String msg = String.format("⏰ Reminder: %s\nDue %s\n\n%s", 
                task.title, timeText, task.description != null ? task.description : "");
        chatPort.send(new OutgoingMessage(telegramUserId, msg, null));
        log.info("Sent reminder for {} ({} min before)", task.taskKey, minutesBefore);
    }

    private void sendOverdueReminder(TaskStub task, long hoursOverdue) {
        String msg = String.format("🔴 OVERDUE: %s\nWas due %d hour(s) ago.", task.title, hoursOverdue);
        chatPort.send(new OutgoingMessage(telegramUserId, msg, null));
        log.info("Sent overdue reminder for {} ({} hrs overdue)", task.taskKey, hoursOverdue);
    }

    private static class TaskStub {
        String taskKey;
        String title;
        String description;
        LocalDateTime dueAt;
    }

    private List<TaskStub> parseTasks(String json) {
        List<TaskStub> tasks = new ArrayList<>();
        try (JsonParser parser = JSON_FACTORY.createParser(json)) {
            if (parser.nextToken() != JsonToken.START_ARRAY) return tasks;
            
            while (parser.nextToken() != JsonToken.END_ARRAY) {
                if (parser.currentToken() == JsonToken.START_OBJECT) {
                    TaskStub stub = new TaskStub();
                    while (parser.nextToken() != JsonToken.END_OBJECT) {
                        String field = parser.currentName();
                        parser.nextToken();
                        if ("taskKey".equals(field)) stub.taskKey = parser.getText();
                        else if ("title".equals(field)) stub.title = parser.getText();
                        else if ("description".equals(field)) stub.description = parser.getText();
                        else if ("dueAt".equals(field)) {
                            String dateStr = parser.getText();
                            if (dateStr.endsWith("Z")) {
                                dateStr = dateStr.substring(0, dateStr.length() - 1);
                            }
                            stub.dueAt = LocalDateTime.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                        }
                        else parser.skipChildren();
                    }
                    if (stub.taskKey != null && stub.dueAt != null) {
                        tasks.add(stub);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Failed to parse tasks JSON from LLM: {}", json, e);
        }
        return tasks;
    }
}
