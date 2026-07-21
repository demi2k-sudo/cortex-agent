package cortex.agent.application;

import cortex.agent.domain.IncomingMessage;
import cortex.agent.port.ChatPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.List;

public final class EventLoop implements Runnable {
    private static final Logger log = LoggerFactory.getLogger(EventLoop.class);
    
    private final ChatPort chat;
    private final MessageRouter router;
    private final Path offsetFile;
    private volatile boolean running = true;

    public EventLoop(ChatPort chat, MessageRouter router, String offsetFilePath) {
        this.chat = chat;
        this.router = router;
        this.offsetFile = Paths.get(offsetFilePath);
    }

    public void stop() {
        this.running = false;
    }

    @Override
    public void run() {
        long offset = loadOffset();
        long backoffMs = 1000;
        
        log.info("Starting EventLoop with offset {}", offset);

        while (running) {
            try {
                List<IncomingMessage> updates = chat.poll(offset, Duration.ofSeconds(25));
                for (IncomingMessage msg : updates) {
                    offset = msg.updateId() + 1;
                    saveOffset(offset);
                    dispatch(msg);
                }
                backoffMs = 1000; // Reset backoff on success
            } catch (Exception e) {
                log.error("loop fault", e);
                try {
                    Thread.sleep(backoffMs);
                    backoffMs = Math.min(backoffMs * 2, 60000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    running = false;
                }
            }
        }
    }

    private void dispatch(IncomingMessage msg) {
        Thread.startVirtualThread(() -> {
            try {
                router.route(msg);
            } catch (Exception e) {
                log.error("Error routing message", e);
            }
        });
    }

    private long loadOffset() {
        try {
            if (Files.exists(offsetFile)) {
                String content = Files.readString(offsetFile).trim();
                return Long.parseLong(content);
            }
        } catch (Exception e) {
            log.warn("Failed to load offset, starting from 0", e);
        }
        return 0;
    }

    private void saveOffset(long offset) {
        try {
            if (offsetFile.getParent() != null && !Files.exists(offsetFile.getParent())) {
                Files.createDirectories(offsetFile.getParent());
            }
            Files.writeString(offsetFile, String.valueOf(offset));
        } catch (IOException e) {
            log.error("Failed to save offset", e);
        }
    }
}
