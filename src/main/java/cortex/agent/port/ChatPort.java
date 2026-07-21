package cortex.agent.port;

import cortex.agent.domain.IncomingMessage;
import cortex.agent.domain.OutgoingMessage;
import java.time.Duration;
import java.util.List;

public interface ChatPort {
    List<IncomingMessage> poll(long offset, Duration timeout) throws RuntimeException;
    void send(OutgoingMessage out);
    void sendTyping(long chatId);
}
