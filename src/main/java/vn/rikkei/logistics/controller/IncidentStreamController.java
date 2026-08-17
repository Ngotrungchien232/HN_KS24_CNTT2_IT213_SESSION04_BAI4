package vn.rikkei.logistics.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;

/**
 * Streams incident analysis token chunks as Server-Sent Events (SSE).
 */
@RestController
@RequestMapping("/api/v1/incident")
public class IncidentStreamController {

    private static final Logger log = LoggerFactory.getLogger(IncidentStreamController.class);

    private final StreamingChatModel chatModel;

    public IncidentStreamController(StreamingChatModel chatModel) {
        this.chatModel = chatModel;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamIncident(
            @RequestParam String rawMessage,
            @RequestParam(defaultValue = "0.5") double temp,
            @RequestParam(defaultValue = "1000") int maxTokens) {

        validateRequest(rawMessage, temp, maxTokens);

        return Flux.defer(() -> {
            OpenAiChatOptions requestOptions = OpenAiChatOptions.builder()
                    .temperature(temp)
                    .maxTokens(maxTokens)
                    .build();

            Prompt prompt = new Prompt(rawMessage, requestOptions);

            log.info("Start incident stream: messageLength={}, temperature={}, maxTokens={}",
                    rawMessage.length(), temp, maxTokens);

            return chatModel.stream(prompt)
                    .map(IncidentStreamController::extractText)
                    .filter(text -> text != null && !text.isEmpty())
                    .doOnComplete(() -> log.info("Incident stream completed"))
                    .doOnCancel(() -> log.info("Incident stream cancelled by client"))
                    .doOnError(error -> log.error("Incident stream failed", error));
        });
    }

    private static String extractText(ChatResponse response) {
        if (response == null || response.getResult() == null
                || response.getResult().getOutput() == null) {
            return null;
        }
        return response.getResult().getOutput().getText();
    }

    private static void validateRequest(String rawMessage, double temp, int maxTokens) {
        if (rawMessage == null || rawMessage.isBlank()) {
            throw badRequest("rawMessage must not be blank");
        }
        if (!Double.isFinite(temp) || temp < 0.0 || temp > 2.0) {
            throw badRequest("temp must be between 0.0 and 2.0");
        }
        if (maxTokens < 1 || maxTokens > 128_000) {
            throw badRequest("maxTokens must be between 1 and 128000");
        }
    }

    private static ResponseStatusException badRequest(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }
}
