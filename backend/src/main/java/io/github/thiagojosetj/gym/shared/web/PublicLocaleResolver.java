package io.github.thiagojosetj.gym.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;

import java.util.List;
import java.util.Locale;

/**
 * Resolves display language preferences for public HTML responses from {@code Accept-Language}.
 * Defaults safely to Brazilian Portuguese ({@code pt-BR}) whenever English is not explicitly
 * preferred or the header is missing or malformed.
 */
public final class PublicLocaleResolver {

    private PublicLocaleResolver() {
    }

    public static boolean prefersEnglish(HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        return prefersEnglish(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
    }

    public static boolean prefersEnglish(String acceptLanguageHeader) {
        if (acceptLanguageHeader == null || acceptLanguageHeader.isBlank()) {
            return false;
        }
        List<Locale.LanguageRange> ranges;
        try {
            ranges = Locale.LanguageRange.parse(acceptLanguageHeader);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        for (Locale.LanguageRange range : ranges) {
            if (range.getWeight() <= 0.0) {
                continue;
            }
            String tag = range.getRange().toLowerCase(Locale.ROOT);
            if ("en".equals(tag) || tag.startsWith("en-")) {
                return true;
            }
            if ("pt".equals(tag) || tag.startsWith("pt-")) {
                return false;
            }
        }
        return false;
    }
}
