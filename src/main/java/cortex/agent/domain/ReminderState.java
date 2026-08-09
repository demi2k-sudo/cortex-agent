package cortex.agent.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks which reminder thresholds have already been sent for a specific task
 * on a given date, preventing duplicate notifications.
 *
 * <p>Thread-safe: uses a ConcurrentHashMap-backed set internally.</p>
 */
public final class ReminderState {
    private final String taskKey;
    private final LocalDate date;
    private final Set<Integer> sentMinutesBefore;
    private Instant lastOverdueReminder;

    public ReminderState(String taskKey, LocalDate date) {
        this.taskKey = taskKey;
        this.date = date;
        this.sentMinutesBefore = ConcurrentHashMap.newKeySet();
        this.lastOverdueReminder = null;
    }

    public String taskKey() { return taskKey; }

    public LocalDate date() { return date; }

    /**
     * Marks the given threshold as sent. Returns true if it was newly added
     * (i.e., the reminder should actually be sent now), false if already sent.
     */
    public boolean markSent(int minutesBefore) {
        return sentMinutesBefore.add(minutesBefore);
    }

    public boolean alreadySent(int minutesBefore) {
        return sentMinutesBefore.contains(minutesBefore);
    }

    public Instant lastOverdueReminder() { return lastOverdueReminder; }

    public void setLastOverdueReminder(Instant instant) {
        this.lastOverdueReminder = instant;
    }
}
