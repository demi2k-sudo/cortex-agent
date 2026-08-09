package cortex.agent.config;

import java.util.Objects;
import java.util.Optional;

public record AgentConfig(
    String telegramBotToken,
    long telegramAllowedUserId,
    String geminiApiKey,
    Optional<String> grokApiKey,
    String nvidiaApiKey,
    String mcpUrl,
    String agentOffsetFile,
    int agentMemoryTurns,
    int agentMaxConcurrent,
    String schedulerTimezone,
    int dailyTaskHour,
    boolean schedulerEnabled
) {
    public static AgentConfig loadFromEnv() {
        return new AgentConfig(
            requireEnv("TELEGRAM_BOT_TOKEN"),
            Long.parseLong(requireEnv("TELEGRAM_ALLOWED_USER_ID")),
            requireEnv("GEMINI_API_KEY"),
            Optional.ofNullable(System.getenv("GROK_API_KEY")),
            requireEnv("NVIDIA_API_KEY"),
            getEnvOrDefault("MCP_URL", "http://127.0.0.1:8080/mcp"),
            getEnvOrDefault("AGENT_OFFSET_FILE", "/var/lib/cortex/offset"),
            Integer.parseInt(getEnvOrDefault("AGENT_MEMORY_TURNS", "10")),
            Integer.parseInt(getEnvOrDefault("AGENT_MAX_CONCURRENT", "3")),
            getEnvOrDefault("SCHEDULER_TIMEZONE", "Asia/Kolkata"),
            Integer.parseInt(getEnvOrDefault("DAILY_TASK_HOUR", "8")),
            Boolean.parseBoolean(getEnvOrDefault("SCHEDULER_ENABLED", "true"))
        );
    }

    private static String requireEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required environment variable: " + name);
        }
        return value.trim().replace("\"", ""); // Trim whitespace and accidental literal quotes
    }

    private static String getEnvOrDefault(String name, String defaultValue) {
        String value = System.getenv(name);
        if (value != null) {
            value = value.trim().replace("\"", "");
        }
        return (value != null && !value.isBlank()) ? value : defaultValue;
    }
}
