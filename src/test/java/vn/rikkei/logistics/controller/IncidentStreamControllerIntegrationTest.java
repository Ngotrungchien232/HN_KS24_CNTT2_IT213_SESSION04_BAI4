package vn.rikkei.logistics.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.ai.model.chat=none")
@AutoConfigureWebTestClient
@Import(IncidentStreamControllerIntegrationTest.FakeModelConfiguration.class)
class IncidentStreamControllerIntegrationTest {

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private AtomicReference<Prompt> capturedPrompt;

    @Test
    void streamsSseAndForwardsDynamicOptions() {
        Flux<String> body = webTestClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/incident/stream")
                        .queryParam("rawMessage", "Xe tải mất tín hiệu GPS")
                        .queryParam("temp", "0.2")
                        .queryParam("maxTokens", "256")
                        .build())
                .accept(MediaType.TEXT_EVENT_STREAM)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM)
                .expectHeader().valueEquals("X-Accel-Buffering", "no")
                .expectHeader().valueEquals("Cache-Control", "no-cache")
                .returnResult(String.class)
                .getResponseBody();

        StepVerifier.create(body)
                .expectNext("Đã tiếp nhận ", "và đang phân tích.")
                .verifyComplete();

        OpenAiChatOptions options = (OpenAiChatOptions) capturedPrompt.get().getOptions();
        assertThat(options.getTemperature()).isEqualTo(0.2);
        assertThat(options.getMaxTokens()).isEqualTo(256);
        assertThat(capturedPrompt.get().getUserMessage().getText())
                .isEqualTo("Xe tải mất tín hiệu GPS");
    }

    @Test
    void usesRequiredDefaultOptions() {
        webTestClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/incident/stream")
                        .queryParam("rawMessage", "Container đến trễ")
                        .build())
                .accept(MediaType.TEXT_EVENT_STREAM)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(String.class)
                .hasSize(2);

        OpenAiChatOptions options = (OpenAiChatOptions) capturedPrompt.get().getOptions();
        assertThat(options.getTemperature()).isEqualTo(0.5);
        assertThat(options.getMaxTokens()).isEqualTo(1000);
    }

    @Test
    void rejectsInvalidDynamicOptionsBeforeCallingModel() {
        webTestClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/incident/stream")
                        .queryParam("rawMessage", "Sự cố")
                        .queryParam("temp", "2.5")
                        .build())
                .exchange()
                .expectStatus().isBadRequest();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeModelConfiguration {

        @Bean
        AtomicReference<Prompt> capturedPrompt() {
            return new AtomicReference<>();
        }

        @Bean
        StreamingChatModel fakeStreamingChatModel(AtomicReference<Prompt> capturedPrompt) {
            return prompt -> {
                capturedPrompt.set(prompt);
                return Flux.just("Đã tiếp nhận ", "và đang phân tích.")
                        .map(text -> new ChatResponse(
                                List.of(new Generation(new AssistantMessage(text)))));
            };
        }
    }
}
