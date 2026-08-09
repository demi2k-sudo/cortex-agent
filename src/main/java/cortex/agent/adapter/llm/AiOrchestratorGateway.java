package cortex.agent.adapter.llm;

import cortex.agent.domain.ConversationContext;
import cortex.agent.domain.ConversationTurn;
import cortex.agent.port.LlmPort;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.http.StreamableHttpMcpTransport;
import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.service.AiServices;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public class AiOrchestratorGateway implements LlmPort {
    private static final Logger log = LoggerFactory.getLogger(AiOrchestratorGateway.class);
    
    private final ChatModel geminiFlash;
    private final Agent agent;

    interface Agent {
        String converse(List<ChatMessage> messages);
    }

    public AiOrchestratorGateway(String geminiApiKey, String mcpUrl) {
        this.geminiFlash = GoogleAiGeminiChatModel.builder()
                .apiKey(geminiApiKey)
                .modelName("gemini-flash-latest")
                .temperature(0.7)
                .returnThinking(true)
                .sendThinking(true)
                .build();

        McpToolProvider toolProvider = null;
        try {
            StreamableHttpMcpTransport transport = new StreamableHttpMcpTransport.Builder()
                    .url(mcpUrl)
                    .logRequests(true)
                    .logResponses(true)
                    .build();


            McpClient mcpClient = new DefaultMcpClient.Builder()
                    .transport(transport)
                    .build();

            toolProvider = McpToolProvider.builder()
                    .mcpClients(List.of(mcpClient))
                    .build();
                    
            log.info("MCP Client successfully connected to {}", mcpUrl);
        } catch (Exception e) {
            log.error("Failed to initialize MCP Client. Tools will not be available.", e);
        }

        var builder = AiServices.builder(Agent.class)
                .chatModel(this.geminiFlash)
                .hallucinatedToolNameStrategy(req -> 
                        dev.langchain4j.data.message.ToolExecutionResultMessage.from(
                                req,
                                "Error: Tool '" + req.name() + "' does not exist. Please use only available tools."
                        )
                );
                
        if (toolProvider != null) {
            builder.toolProvider(toolProvider);
        }

        this.agent = builder.build();
    }

    @Override
    public String converse(ConversationContext ctx) {
        List<ChatMessage> messages = new ArrayList<>();
        
        if (ctx.systemPrompt() != null && !ctx.systemPrompt().isBlank()) {
            messages.add(SystemMessage.from(ctx.systemPrompt()));
        }

        for (ConversationTurn turn : ctx.history()) {
            if ("USER".equalsIgnoreCase(turn.role())) {
                messages.add(UserMessage.from(turn.content()));
            } else {
                messages.add(AiMessage.from(turn.content()));
            }
        }

        return agent.converse(messages);
    }
}
