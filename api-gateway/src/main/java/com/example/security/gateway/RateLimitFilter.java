package com.example.security.gateway;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simple in-memory fixed-window limiter for learning only.
 * Production: use Kong/WSO2/Redis-backed rate limiting, not a local map.
 */
@Component
class RateLimitFilter implements GlobalFilter, Ordered {
    private static final int MAX_REQUESTS_PER_MINUTE = 30;
    private final Map<String, Window> counters = new ConcurrentHashMap<>();

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        if (path.startsWith("/actuator")) return chain.filter(exchange);

        return exchange.getPrincipal()
                .map(p -> "user:" + p.getName())
                .defaultIfEmpty("ip:" + exchange.getRequest().getRemoteAddress())
                .flatMap(key -> {
                    Window window = counters.compute(key, (k, existing) -> {
                        long minute = Instant.now().getEpochSecond() / 60;
                        if (existing == null || existing.minute != minute) return new Window(minute);
                        return existing;
                    });

                    int count = window.count.incrementAndGet();
                    exchange.getResponse().getHeaders().add("X-RateLimit-Limit", String.valueOf(MAX_REQUESTS_PER_MINUTE));
                    exchange.getResponse().getHeaders().add("X-RateLimit-Used", String.valueOf(count));

                    if (count > MAX_REQUESTS_PER_MINUTE) {
                        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                        return exchange.getResponse().setComplete();
                    }
                    return chain.filter(exchange);
                });
    }

    @Override public int getOrder() { return -1; }
    private static class Window { long minute; AtomicInteger count = new AtomicInteger(); Window(long minute) { this.minute = minute; } }
}
