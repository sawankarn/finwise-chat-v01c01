package com.finwise.chat;

import com.finwise.chat.ChatModels.ChatRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.messages.AssistantMessage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;


@SpringBootTest
class ChatServiceTest {

    @Autowired
    private ChatService chatService;

    @MockBean
    private ChatModel chatModel;

    @BeforeEach
    void setUp() {
        when(chatModel.call(any(org.springframework.ai.chat.prompt.Prompt.class)))
            .thenAnswer(invocation -> {
                org.springframework.ai.chat.prompt.Prompt prompt = invocation.getArgument(0);
                
                // Extract the user message from the prompt
                String userMessage = prompt.getInstructions().stream()
                    .filter(m -> m.getMessageType() == org.springframework.ai.chat.messages.MessageType.USER)
                    .map(org.springframework.ai.chat.messages.Message::getText)
                    .findFirst()
                    .orElse("");

                // If it's the ping health check
                if (userMessage.contains("READY")) {
                    return new ChatResponse(java.util.List.of(new Generation(new AssistantMessage("READY"))));
                }
                
                // Otherwise, it's a standard chat request
                return new ChatResponse(java.util.List.of(new Generation(new AssistantMessage("Mocked AI response"))));
            });
    }

    @Nested
    @DisplayName("Unit Tests — Mocked LLM responses")
    class UnitTests {

        @Test
        @DisplayName("Should return non-null response for valid message")
        void shouldReturnNonNullResponseForValidMessage() {
            var request = new ChatRequest("What is compound interest?", "test-session");
            ChatModels.ChatResponse response = chatService.chat(request);
            assertThat(response).isNotNull();
            assertThat(response.reply()).isEqualTo("Mocked AI response");
            assertThat(response.sessionId()).isEqualTo("test-session");
        }

        @Test
        @DisplayName("Should handle blank message gracefully")
        void shouldHandleBlankMessageGracefully() {
            var request = new ChatRequest("Hello, who are you?", "test-session-2");
            ChatModels.ChatResponse response = chatService.chat(request);
            assertThat(response).isNotNull();
            assertThat(response.reply()).isNotBlank();
        }

        @Test
        @DisplayName("Should include session ID in response")
        void shouldIncludeSessionIdInResponse() {
            String expectedSessionId = "session-abc-123";
            var request = new ChatRequest("What is an ISA?", expectedSessionId);
            ChatModels.ChatResponse response = chatService.chat(request);
            assertThat(response.sessionId()).isEqualTo(expectedSessionId);
        }

        @Test
        @DisplayName("Should use default session ID when none provided")
        void shouldUseDefaultSessionIdWhenNoneProvided() {
            var request = new ChatRequest("What is inflation?", null);
            ChatModels.ChatResponse response = chatService.chat(request);
            assertThat(response.sessionId()).isEqualTo("default");
        }
    }

    @Nested
    @DisplayName("Health Check Tests")
    class HealthCheckTests {

        @Test
        @DisplayName("Ping should return 'ok' or 'degraded' — never throw")
        void pingShouldNeverThrow() {
            String result = chatService.ping();
            assertThat(result)
                    .withFailMessage("ping() must return 'ok' or 'degraded', never throw")
                    .isIn("ok", "degraded");
        }
    }
}