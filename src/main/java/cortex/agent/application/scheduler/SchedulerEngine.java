package cortex.agent.application.scheduler;

import cortex.agent.domain.ScheduledEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Threaded engine that drives the scheduled event system.
 * Initializes recurring jobs for daily task creation and minute-by-minute reminders.
 */
public final class SchedulerEngine implements Runnable {
    private static final Logger log = LoggerFactory.getLogger(SchedulerEngine.class);
    
    private final ScheduledExecutorService executor;
    private final DailyTaskCreator dailyTaskCreator;
    private final ReminderService reminderService;
    private final ZoneId timezone;
    private final int dailyTaskHour;
    private final List<ScheduledEvent> configuredEvents;

    public SchedulerEngine(DailyTaskCreator dailyTaskCreator, ReminderService reminderService, ZoneId timezone, int dailyTaskHour) {
        this.dailyTaskCreator = dailyTaskCreator;
        this.reminderService = reminderService;
        this.timezone = timezone;
        this.dailyTaskHour = dailyTaskHour;
        this.executor = Executors.newScheduledThreadPool(1);
        
        // Configure standard events
        this.configuredEvents = List.of(
            new ScheduledEvent("BIBLE_READING", 9, 0, "📖 Bible Reading", "bible"),
            new ScheduledEvent("GYM", 20, 0, "💪 Gym Workout", "gym")
        );
    }

    public void stop() {
        executor.shutdownNow();
    }

    @Override
    public void run() {
        log.info("Starting SchedulerEngine. Timezone={}, DailyTaskHour={}", timezone, dailyTaskHour);

        // Schedule the reminder tick every 1 minute
        executor.scheduleAtFixedRate(
                this::runReminderTickSafe,
                15, 1, TimeUnit.MINUTES
        );

        // Schedule the daily task creation
        scheduleNextDailyRun();
    }

    private void runReminderTickSafe() {
        try {
            reminderService.checkAndSendReminders();
        } catch (Exception e) {
            log.error("Error during reminder tick", e);
        }
    }

    private void scheduleNextDailyRun() {
        LocalDateTime now = LocalDateTime.now(timezone);
        LocalDateTime nextRun = now.withHour(dailyTaskHour).withMinute(0).withSecond(0).withNano(0);
        
        if (now.compareTo(nextRun) >= 0) {
            // It's already past 8 AM today, schedule for tomorrow
            nextRun = nextRun.plusDays(1);
        }

        long delayMinutes = Duration.between(now, nextRun).toMinutes();
        log.info("Next daily task creation scheduled for {} (in {} minutes)", nextRun, delayMinutes);

        executor.schedule(() -> {
            try {
                dailyTaskCreator.createDailyTasks(configuredEvents);
            } catch (Exception e) {
                log.error("Error during daily task creation", e);
            } finally {
                // Reschedule for the next day
                scheduleNextDailyRun();
            }
        }, delayMinutes, TimeUnit.MINUTES);
    }
}
