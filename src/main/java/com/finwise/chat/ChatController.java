package com.finwise.chat;

import com.finwise.chat.ChatModels.ChatRequest;
import com.finwise.chat.ChatModels.ChatResponse;
import com.finwise.chat.ChatModels.HealthResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * FinWise Chat REST Controller — Volume 1, Chapter 1
 *
 * <p>Exposes the AI chat capability as a REST API.
 * Follows standard Spring MVC patterns — nothing AI-specific here.
 * The controller's job is routing + validation; the AI logic lives in
 * {@link ChatService}.
 *
 * <h2>Endpoints</h2>
 * <ul>
 *   <li>{@code POST /api/chat}        — Send a message, get a response</li>
 *   <li>{@code GET  /api/chat/health} — Check if the LLM is reachable</li>
 * </ul>
 *
 * <h2>FinWise Context</h2>
 * Sarah's first REST endpoint for FinWise Chat. Simple, clean, production-ready.
 * In Chapter 2, she'll add a streaming endpoint for real-time token delivery.
 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    /**
     * Main chat endpoint — accepts a user message and returns the AI response.
     *
     * <pre>
     * POST /api/chat
     * Content-Type: application/json
     *
     * {
     *   "message": "What is compound interest?",
     *   "sessionId": "user-123"   (optional)
     * }
     *
     * Response 200 OK:
     * {
     *   "reply": "Compound interest is...",
     *   "sessionId": "user-123",
     *   "model": "gpt-4o-mini"
     * }
     * </pre>
     *
     * <p>{@code @Valid} triggers Jakarta Validation on the request body.
     * If {@code message} is blank or > 4000 chars, Spring returns 400 Bad Request
     * automatically — no LLM call is made.
     *
     * @param request Validated chat request
     * @return 200 OK with AI response, or 400 for invalid input
     */
    @PostMapping(
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        log.debug("Incoming chat request | sessionId={}", request.sessionId());
        ChatResponse response = chatService.chat(request);
        return ResponseEntity.ok(response);
    }

    /**
     * AI health check endpoint — verifies the LLM provider is reachable.
     *
     * <pre>
     * GET /api/chat/health
     *
     * Response 200 OK:
     * {
     *   "status": "ok",
     *   "provider": "openai",
     *   "latencyMs": 342
     * }
     * </pre>
     *
     * <p>This is separate from Spring Boot Actuator's {@code /actuator/health}.
     * It specifically pings the LLM, whereas Actuator reports on the
     * application itself.
     *
     * <p>In production, this endpoint is called by:
     * <ul>
     *   <li>Kubernetes readiness probes (Chapter 9)</li>
     *   <li>Circuit breakers to detect provider outages (Chapter 6)</li>
     *   <li>Monitoring dashboards (Chapter 9)</li>
     * </ul>
     *
     * @return Health status with provider name and latency
     */
    @GetMapping("/health")
    public ResponseEntity<HealthResponse> health() {
        long start = System.currentTimeMillis();
        String status = chatService.ping();
        long latency = System.currentTimeMillis() - start;

        // Determine active provider from environment
        // (simplified — production version reads from actuator/env)
        String provider = System.getenv("OPENAI_API_KEY") != null ? "openai" : "ollama";

        return ResponseEntity.ok(new HealthResponse(status, provider, latency));
    }
}
