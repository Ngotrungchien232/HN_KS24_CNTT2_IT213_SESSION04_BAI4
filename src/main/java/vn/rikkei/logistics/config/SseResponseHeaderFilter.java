package vn.rikkei.logistics.config;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Prevents Nginx and intermediary caches from buffering the incident SSE stream.
 */
@Component
public class SseResponseHeaderFilter implements WebFilter {

    private static final String INCIDENT_STREAM_PATH = "/api/v1/incident/stream";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (INCIDENT_STREAM_PATH.equals(exchange.getRequest().getPath().value())) {
            exchange.getResponse().getHeaders().set("X-Accel-Buffering", "no");
            exchange.getResponse().getHeaders().set(HttpHeaders.CACHE_CONTROL, "no-cache");
        }
        return chain.filter(exchange);
    }
}
