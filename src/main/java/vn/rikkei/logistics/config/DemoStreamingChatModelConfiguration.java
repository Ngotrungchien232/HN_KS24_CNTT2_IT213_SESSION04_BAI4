package vn.rikkei.logistics.config;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import reactor.core.publisher.Flux;

/**
 * Local deterministic model used only to demonstrate the real HTTP/SSE pipeline
 * without requiring an OpenAI API key. Production uses Spring AI's active model.
 */
@Configuration
@Profile("demo")
public class DemoStreamingChatModelConfiguration {

    private static final Logger log = LoggerFactory.getLogger(DemoStreamingChatModelConfiguration.class);

    @Bean
    StreamingChatModel demoStreamingChatModel() {
        return this::streamDemoResponse;
    }

    private Flux<ChatResponse> streamDemoResponse(Prompt prompt) {
        OpenAiChatOptions options = (OpenAiChatOptions) prompt.getOptions();
        log.info("Demo model received request options: temperature={}, maxTokens={}",
                options.getTemperature(), options.getMaxTokens());

        List<String> chunks = List.of(
                "Đã tiếp nhận sự cố. ",
                "Mức độ ưu tiên: cao. ",
                "Đề xuất: kiểm tra GPS, liên hệ tài xế ",
                "và điều phối xe thay thế ngay.");

        return Flux.fromIterable(chunks)
                .delayElements(Duration.ofMillis(180))
                .map(this::toChatResponse);
    }

    private ChatResponse toChatResponse(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
