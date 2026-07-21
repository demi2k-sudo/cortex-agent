package cortex.agent.adapter.llm;

import cortex.agent.domain.ConversationContext;
import cortex.agent.domain.ConversationTurn;
import cortex.agent.port.LlmPort;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;

import java.util.ArrayList;
import java.util.List;

public class AiOrchestratorGateway implements LlmPort {
    private final ChatLanguageModel geminiFlash;

    public AiOrchestratorGateway(String geminiApiKey) {
        // Initialize the LangChain4j Gemini model
        // We use Flash by default as it is fast and cheap for agentic workflows
        this.geminiFlash = GoogleAiGeminiChatModel.builder()
                .apiKey(geminiApiKey)
                .modelName("gemini-flash-latest")
                .temperature(0.7)
                .build();
    }

    @Override
    public String converse(ConversationContext ctx) {
        List<ChatMessage> messages = new ArrayList<>();
        
        // 1. Add System Prompt
        if (ctx.systemPrompt() != null && !ctx.systemPrompt().isBlank()) {
            messages.add(SystemMessage.from(ctx.systemPrompt()));
        }

        // 2. Add Conversation History
        for (ConversationTurn turn : ctx.history()) {
            if ("USER".equalsIgnoreCase(turn.role())) {
                messages.add(UserMessage.from(turn.content()));
            } else {
                messages.add(AiMessage.from(turn.content()));
            }
        }

        // 3. Call the Model
        // (Note: In the next step, we will add MCP Tool execution logic here!)
        ChatResponse response = geminiFlash.chat(messages);
        
        return response.aiMessage().text();
    }
}
