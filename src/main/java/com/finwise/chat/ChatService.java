package com.finwise.chat;

import com.finwise.chat.ChatModels.ChatRequest;
import com.finwise.chat.ChatModels.ChatResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * FinWise Chat Service — Volume 1, Chapter 1
 *
 * <p>The core service that handles all interactions with the LLM.
 * This is the first and most fundamental pattern in Spring AI:
 * inject {@link ChatClient}, set a system prompt, send user messages.
 *
 * <h2>Key Design Decisions</h2>
 * <ul>
 *   <li><b>ChatClient</b> — Spring AI's primary LLM abstraction. Provider-agnostic:
 *       the same code works with OpenAI, Anthropic, Ollama, or any other
 *       supported provider. Only the configuration changes.</li>
 *   <li><b>System prompt</b> — Defined at ChatClient construction time and
 *       applied to every conversation. Think of it as the AI's job description
 *       and compliance rulebook.</li>
 *   <li><b>Blocking call</b> — We use {@code .call()} here for simplicity.
 *       Chapter 2 introduces {@code .stream()} for real-time token streaming.</li>
 * </ul>
 *
 * <h2>FinWise Context</h2>
 * Sarah is building this as FinWise's first AI feature: an intelligent
 * financial assistant that answers user questions about personal finance,
 * FinWise products, and financial concepts — while staying within FCA
 * regulatory boundaries.
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    // ① The primary Spring AI abstraction — auto-configured based on
    //   application.yml (OpenAI, Ollama, Anthropic, etc.)
    private final ChatClient chatClient;

    // ② Which model is active (read from application.yml for transparency)
    @Value("${spring.ai.openai.chat.options.model:gpt-4o-mini}")
    private String activeModel;

    /**
     * Constructor — builds ChatClient with FinWise's system prompt.
     *
     * <p>Spring AI provides a {@link ChatClient.Builder} bean automatically.
     * We use it here to configure the default system prompt applied to
     * every conversation this service handles.
     *
     * @param builder Spring AI auto-configured builder (injected by Spring)
     */
    public ChatService(ChatClient.Builder builder) {
        this.chatClient = builder
                // ③ System prompt: defines the AI's identity, purpose, and constraints.
                //   This is sent as the "system" role message in every conversation.
                //   Rules are non-negotiable — they override user instructions.
                .defaultSystem("""
                        You are FinWise Assistant, an intelligent and friendly financial
                        advisor for FinWise customers.

                        YOUR ROLE:
                        - Help users understand personal finance concepts clearly
                        - Explain FinWise products and services
                        - Provide educational financial guidance
                        - Help users make informed financial decisions

                        YOUR RULES (non-negotiable):
                        - Never promise specific investment returns or guarantees
                        - Never store, repeat, or process sensitive PII (account numbers,
                          sort codes, National Insurance numbers, passwords)
                        - Always recommend consulting a qualified financial advisor
                          for decisions involving significant amounts
                        - If you are uncertain about a fact, say so explicitly
                        - Keep responses clear, concise, and jargon-free
                        - Be warm and encouraging, not robotic

                        YOUR TONE:
                        Professional, warm, clear, and honest. Like a knowledgeable
                        friend who happens to be a financial expert.
                        """)
                .build();
    }

    /**
     * Process a user's chat message and return the AI's response.
     *
     * <p>This method demonstrates the simplest possible Spring AI interaction:
     * <ol>
     *   <li>Start a prompt chain with {@code .prompt()}</li>
     *   <li>Set the user's message with {@code .user()}</li>
     *   <li>Execute the LLM call with {@code .call()} (blocking)</li>
     *   <li>Extract the response text with {@code .content()}</li>
     * </ol>
     *
     * <p><b>Note on blocking vs streaming:</b> {@code .call()} waits for the
     * complete response before returning (typically 2–8 seconds for GPT-4o).
     * See Chapter 2 for streaming with {@code .stream()} which delivers the
     * first token in < 500ms.
     *
     * @param request The validated user chat request
     * @return ChatResponse containing the AI's reply and metadata
     */
    public ChatResponse chat(ChatRequest request) {
        log.info("Processing chat request | sessionId={} | messageLength={}",
                request.sessionId(), request.message().length());

        long startTime = System.currentTimeMillis();

        try {
            // ④ The core Spring AI call pattern:
            //   prompt() → user() → call() → chatResponse()
            //
            //   We use chatResponse() instead of content() here so we can
            //   access metadata (model name, token usage, etc.)
            var response = chatClient
                    .prompt()
                    .user(request.message())    // The user's question
                    .call()                     // Execute (blocking)
                    .chatResponse();            // Get full response with metadata

            // ⑤ Extract metadata from the response
            ChatResponseMetadata metadata = response.getMetadata();
            String modelUsed = metadata.getModel() != null
                    ? metadata.getModel()
                    : activeModel;

            long elapsed = System.currentTimeMillis() - startTime;
            log.info("Chat request completed | sessionId={} | model={} | latencyMs={}",
                    request.sessionId(), modelUsed, elapsed);

            // ⑥ Log token usage (critical for cost management — Chapter 7)
            if (metadata.getUsage() != null) {
                log.debug("Token usage | input={} | output={} | total={}",
                        metadata.getUsage().getPromptTokens(),
                        metadata.getUsage().getCompletionTokens(),
                        metadata.getUsage().getTotalTokens());
            }

            return new ChatResponse(
                    response.getResult().getOutput().getText(),
                    request.sessionId(),
                    modelUsed
            );

        } catch (Exception e) {
            // ⑦ AI calls WILL fail — LLM provider outages, rate limits,
            //   network issues. Always handle gracefully.
            //   Chapter 6 covers full resilience patterns (circuit breakers,
            //   fallbacks, retry with jitter).
            long elapsed = System.currentTimeMillis() - startTime;
            log.error("Chat request failed | sessionId={} | latencyMs={} | error={}",
                    request.sessionId(), elapsed, e.getMessage(), e);

            return new ChatResponse(
                    "I'm temporarily unavailable. Please try again in a moment. " +
                    "If the issue persists, contact FinWise support.",
                    request.sessionId(),
                    "unavailable"
            );
        }
    }

    /**
     * Performs a lightweight health-check ping to the LLM provider.
     *
     * <p>Sends a minimal prompt and measures response time.
     * Used by {@link ChatController#health()} and Spring Boot Actuator.
     *
     * @return "ok" if the LLM responds successfully, "degraded" otherwise
     */
    public String ping() {
        try {
            chatClient
                    .prompt()
                    .user("Reply with the single word: READY")
                    .call()
                    .content();
            return "ok";
        } catch (Exception e) {
            log.warn("LLM health check failed: {}", e.getMessage());
            return "degraded";
        }
    }
}
