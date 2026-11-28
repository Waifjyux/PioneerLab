package de.waifjyux.satisfactorycalculator;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Protects the server against single clients that send too much:
 * - requests larger than pioneerlab.guard.max-request-kb (default 4096 kB, a pasted save is at most ~2 MB) get 413,
 * - more than pioneerlab.guard.requests-per-second (default 20, sustained, bursts up to 3x) per IP get 429.
 * A normal user sends a few requests per second while dragging, so this only hits scripts. Behind the reverse proxy
 * the IP comes from X-Forwarded-For (server.forward-headers-strategy=native in the prod profile).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestGuard extends OncePerRequestFilter {

    private final long maxBytes;
    private final double perSecond;
    private final double burst;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private volatile long lastCleanup = System.currentTimeMillis();

    public RequestGuard(@Value("${pioneerlab.guard.max-request-kb:4096}") long maxKb,
                        @Value("${pioneerlab.guard.requests-per-second:20}") double perSecond) {
        this.maxBytes = maxKb * 1024;
        this.perSecond = perSecond;
        this.burst = perSecond * 3;
    }

    // token bucket per IP
    private static final class Bucket {
        double tokens;
        long last;

        Bucket(double tokens, long last) {
            this.tokens = tokens;
            this.last = last;
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > maxBytes) {
            response.sendError(413, "Request too large");
            return;
        }
        if (!allowed(request.getRemoteAddr())) {
            response.setHeader("Retry-After", "2");
            response.sendError(429, "Too many requests");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean allowed(String ip) {
        long now = System.currentTimeMillis();
        cleanup(now);
        Bucket bucket = buckets.computeIfAbsent(ip, k -> new Bucket(burst, now));
        synchronized (bucket) {
            bucket.tokens = Math.min(burst, bucket.tokens + (now - bucket.last) / 1000.0 * perSecond);
            bucket.last = now;
            if (bucket.tokens < 1) {
                return false;
            }
            bucket.tokens -= 1;
            return true;
        }
    }

    // forget IPs that were quiet for a minute (keeps the map small)
    private void cleanup(long now) {
        if (now - lastCleanup < 60_000) {
            return;
        }
        lastCleanup = now;
        buckets.entrySet().removeIf(e -> now - e.getValue().last > 60_000);
    }

}
