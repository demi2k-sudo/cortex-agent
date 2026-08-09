package cortex.agent.adapter.llm;

import cortex.agent.domain.ConversationContext;
import cortex.agent.domain.ConversationTurn;
import cortex.agent.port.LlmPort;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.http.StreamableHttpMcpTransport;
import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.service.AiServices;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * LLM adapter that routes to NVIDIA AI Endpoints (OpenAI-compatible API).
 * Uses the LangChain4j OpenAI provider pointed at NVIDIA's base URL.
 */
public class NvidiaGateway implements LlmPort {
    private static final Logger log = LoggerFactory.getLogger(NvidiaGateway.class);
    private static final String NVIDIA_BASE_URL = "https://integrate.api.nvidia.com/v1";

    private final ChatModel nvidiaModel;
    private final Agent agent;

    interface Agent {
        String converse(List<ChatMessage> messages);
    }

    public NvidiaGateway(String nvidiaApiKey, String modelName, String mcpUrl) {
        this.nvidiaModel = OpenAiChatModel.builder()
                .baseUrl(NVIDIA_BASE_URL)
                .apiKey(nvidiaApiKey)
                .modelName(modelName)
                .temperature(1.0)
                .topP(1.0)
                .maxTokens(4096)
                .logRequests(true)
                .logResponses(true)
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

            log.info("NVIDIA Gateway: MCP Client connected to {}", mcpUrl);
        } catch (Exception e) {
            log.error("NVIDIA Gateway: Failed to initialize MCP Client. Tools unavailable.", e);
        }

        var builder = AiServices.builder(Agent.class)
                .chatModel(this.nvidiaModel)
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
        log.info("NVIDIA Gateway initialised — model={}, baseUrl={}", modelName, NVIDIA_BASE_URL);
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
