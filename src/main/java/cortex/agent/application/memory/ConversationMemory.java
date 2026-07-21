package cortex.agent.application.memory;

import cortex.agent.domain.ConversationTurn;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ConversationMemory {
    private final int maxTurns;
    private final Map<Long, List<ConversationTurn>> store = new ConcurrentHashMap<>();

    public ConversationMemory(int maxTurns) {
        this.maxTurns = maxTurns;
    }

    public void addTurn(long chatId, ConversationTurn turn) {
        store.compute(chatId, (id, history) -> {
            if (history == null) {
                history = new ArrayList<>();
            }
            history.add(turn);
            
            // Keep only the last `maxTurns` items (FIFO ring buffer behavior)
            if (history.size() > maxTurns) {
                history = new ArrayList<>(history.subList(history.size() - maxTurns, history.size()));
            }
            return history;
        });
    }

    public List<ConversationTurn> getHistory(long chatId) {
        List<ConversationTurn> history = store.get(chatId);
        return history != null ? Collections.unmodifiableList(history) : List.of();
    }
}
