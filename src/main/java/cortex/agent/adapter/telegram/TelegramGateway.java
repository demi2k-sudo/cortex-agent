package cortex.agent.adapter.telegram;

import cortex.agent.domain.IncomingMessage;
import cortex.agent.domain.OutgoingMessage;
import cortex.agent.port.ChatPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

public class TelegramGateway implements ChatPort {
    private static final Logger log = LoggerFactory.getLogger(TelegramGateway.class);
    private final String baseUrl;
    private final HttpClient httpClient;

    public TelegramGateway(String botToken) {
        this.baseUrl = "https://api.telegram.org/bot" + botToken;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_2)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Override
    public List<IncomingMessage> poll(long offset, Duration timeout) {
        String url = baseUrl + "/getUpdates?offset=" + offset + "&timeout=" + timeout.toSeconds();
        
        // Debug: Log the URL but redact the token
        String safeUrl = url.replaceAll("bot\\d+:[A-Za-z0-9_-]+", "bot[REDACTED]");
        log.info("Polling Telegram URL: {}", safeUrl);
        
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(timeout.plusSeconds(5))
                .GET()
                .build();

        try {
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() == 200) {
                return TelegramJson.parseUpdates(response.body());
            } else {
                log.warn("Telegram poll returned status: {}", response.statusCode());
                throw new RuntimeException("Telegram API error: " + response.statusCode());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Poll interrupted", e);
        } catch (Exception e) {
            throw new RuntimeException("Network error during poll", e);
        }
    }

    @Override
    public void send(OutgoingMessage out) {
        String jsonBody = String.format("{\"chat_id\":%d,\"text\":\"%s\"}", 
            out.chatId(), escapeJson(out.text()));
            
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/sendMessage"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.error("Failed to send message: {}", response.body());
            }
        } catch (Exception e) {
            log.error("Error sending message", e);
        }
    }

    @Override
    public void sendTyping(long chatId) {
        String jsonBody = String.format("{\"chat_id\":%d,\"action\":\"typing\"}", chatId);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/sendChatAction"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();
        try {
            httpClient.send(request, HttpResponse.BodyHandlers.discarding());
        } catch (Exception e) {
            log.debug("Failed to send typing indicator", e);
        }
    }

    private String escapeJson(String text) {
        return text.replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }
}
