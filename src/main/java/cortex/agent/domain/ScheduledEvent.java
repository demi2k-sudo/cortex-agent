package cortex.agent.domain;

/**
 * Represents a recurring daily event that the scheduler will auto-create as a task.
 *
 * @param name           unique identifier, e.g. "BIBLE_READING", "GYM"
 * @param dueHour        hour of day the task is due (24h format, IST)
 * @param dueMinute      minute of the hour the task is due
 * @param taskTitle      human-friendly title sent to Telegram, e.g. "📖 Bible Reading"
 * @param noteSearchTerm keyword used to find previous-day notes for summary generation
 */
public record ScheduledEvent(
    String name,
    int dueHour,
    int dueMinute,
    String taskTitle,
    String noteSearchTerm
) {}
