package io.github.thiagojosetj.gym.shared.ratelimit;

import io.github.thiagojosetj.gym.shared.ratelimit.PublicRateLimiter.Decision;
import io.github.thiagojosetj.gym.shared.ratelimit.PublicRateLimiter.Scope;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Enforces sliding-window rate limits on unauthenticated public endpoints inside the Spring
 * Security filter chain. Intentionally not annotated as a {@code @Component} so the servlet
 * container does not register it a second time outside the security chain.
 */
public class PublicEndpointRateLimitFilter extends OncePerRequestFilter {

    private static final Pattern SAFE_IP_PATTERN = Pattern.compile("^[0-9a-fA-F:.]{2,64}$");

    private final PublicRateLimiter rateLimiter;
    private final RateLimitProperties properties;
    private final ObjectMapper objectMapper;

    public PublicEndpointRateLimitFilter(
            PublicRateLimiter rateLimiter,
            RateLimitProperties properties,
            ObjectMapper objectMapper) {
        this.rateLimiter = rateLimiter;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String path = normalizedPath(request);
        Scope scope = resolveScope(request.getMethod(), path);
        if (scope == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = resolveClientIp(request);
        Decision decision = rateLimiter.tryConsume(scope, clientIp);
        if (decision.allowed()) {
            filterChain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
        if (path.startsWith("/api/")) {
            ProblemDetail detail = ProblemDetail.forStatusAndDetail(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many requests. Please try again later.");
            detail.setTitle("RATE_LIMIT_EXCEEDED");
            detail.setProperty("code", "RATE_LIMIT_EXCEEDED");
            response.setContentType("application/problem+json;charset=UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(detail));
        } else {
            response.setContentType("text/html;charset=UTF-8");
            response.setHeader(
                    "Content-Security-Policy",
                    "default-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'");
            response.setHeader("X-Content-Type-Options", "nosniff");
            response.setHeader("Referrer-Policy", "no-referrer");
            response.setHeader("Cache-Control", "no-store");
            response.getWriter().write(
                    "<!DOCTYPE html><html lang=\"pt-BR\"><meta charset=\"UTF-8\">"
                            + "<title>Muitas requisições — FlowGym</title>"
                            + "<body><h1>Muitas requisições</h1>"
                            + "<p>Aguarde alguns segundos antes de tentar novamente.</p></body></html>");
        }
    }

    private String resolveClientIp(HttpServletRequest request) {
        if (properties.trustForwardedFor()) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.trim().isEmpty()) {
                String first = forwarded.split(",")[0].trim();
                if (SAFE_IP_PATTERN.matcher(first).matches()) {
                    return first;
                }
            }
        }
        return request.getRemoteAddr();
    }

    private static Scope resolveScope(String method, String path) {
        if ("POST".equalsIgnoreCase(method) && path.startsWith("/api/v1/auth/")) {
            return Scope.AUTH;
        }
        if ("GET".equalsIgnoreCase(method)) {
            if (path.startsWith("/api/v1/shares/") && path.length() > "/api/v1/shares/".length()) {
                return Scope.PUBLIC_SHARE;
            }
            if (path.startsWith("/s/") && path.length() > "/s/".length()) {
                return Scope.PUBLIC_SHARE;
            }
        }
        return null;
    }

    private static String normalizedPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }
}
