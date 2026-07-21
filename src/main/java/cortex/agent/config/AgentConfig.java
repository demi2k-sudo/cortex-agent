package cortex.agent.config;

import java.util.Objects;
import java.util.Optional;

public record AgentConfig(
    String telegramBotToken,
    long telegramAllowedUserId,
    String geminiApiKey,
    Optional<String> grokApiKey,
    String mcpUrl,
    String mcpSharedToken,
    String agentOffsetFile,
    int agentMemoryTurns,
    int agentMaxConcurrent
) {
    public static AgentConfig loadFromEnv() {
        return new AgentConfig(
            requireEnv("TELEGRAM_BOT_TOKEN"),
            Long.parseLong(requireEnv("TELEGRAM_ALLOWED_USER_ID")),
            requireEnv("GEMINI_API_KEY"),
            Optional.ofNullable(System.getenv("GROK_API_KEY")),
            getEnvOrDefault("MCP_URL", "http://127.0.0.1:8080/mcp"),
            requireEnv("MCP_SHARED_TOKEN"),
            getEnvOrDefault("AGENT_OFFSET_FILE", "/var/lib/cortex/offset"),
            Integer.parseInt(getEnvOrDefault("AGENT_MEMORY_TURNS", "10")),
            Integer.parseInt(getEnvOrDefault("AGENT_MAX_CONCURRENT", "3"))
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
