package io.github.thiagojosetj.gym.domain.sharing;

import java.util.Locale;

/**
 * Pure parser and formatter for FlowGym share codes, deep links, and public HTTPS links
 * (PRODUCT_SPEC §14, ADR-0047).
 *
 * <p>Compatible with Android API 28+ without core library desugaring.
 */
public final class ShareLinkParser {

    /** Unambiguous Crockford-like alphabet (excludes 0, 1, I, L, O). */
    public static final String CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    public static final int CODE_LENGTH = 8;
    public static final int MIN_TOKEN_LENGTH = 20;
    public static final int MAX_TOKEN_LENGTH = 64;
    public static final String DEFAULT_PUBLIC_BASE_URL = "https://flowgym.example";
    public static final String CUSTOM_SCHEME_PREFIX = "flowgym://share/";

    private ShareLinkParser() {
    }

    /**
     * Extracts and normalizes either an 8-character share code or an opaque URL-safe share token
     * from raw user input, a {@code flowgym://share/<code>} deep link, or an HTTPS share URL.
     *
     * @return normalized short code (uppercase, no dashes) or exact opaque token, or {@code null}
     * when the input is blank or syntactically invalid.
     */
    public static String normalizeCodeOrToken(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String candidate = extractFromUriIfPresent(trimmed);
        if (candidate == null || candidate.isEmpty()) {
            return null;
        }
        String compactUpper = stripSeparators(candidate).toUpperCase(Locale.ROOT);
        if (isValidShortCode(compactUpper)) {
            return compactUpper;
        }
        if (isValidOpaqueToken(candidate)) {
            return candidate;
        }
        return null;
    }

    /** Formats an 8-character short code as {@code XXXX-XXXX} for display, or returns input as-is. */
    public static String formatCodeForDisplay(String code) {
        if (code == null) {
            return "";
        }
        String normalized = stripSeparators(code.trim()).toUpperCase(Locale.ROOT);
        if (normalized.length() == CODE_LENGTH && isValidShortCode(normalized)) {
            return normalized.substring(0, 4) + "-" + normalized.substring(4);
        }
        return code.trim();
    }

    /** Builds the public HTTPS share URL for the given normalized code. */
    public static String buildShareUrl(String publicBaseUrl, String code) {
        String base = publicBaseUrl == null ? "" : publicBaseUrl.trim();
        if (base.isEmpty()) {
            base = DEFAULT_PUBLIC_BASE_URL;
        }
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/s/" + code;
    }

    /** Builds the custom URI deep link {@code flowgym://share/<code>}. */
    public static String buildDeepLink(String code) {
        return CUSTOM_SCHEME_PREFIX + code;
    }

    public static boolean isValidShortCode(String code) {
        if (code == null || code.length() != CODE_LENGTH) {
            return false;
        }
        for (int i = 0; i < CODE_LENGTH; i++) {
            if (CODE_ALPHABET.indexOf(code.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }

    public static boolean isValidOpaqueToken(String token) {
        if (token == null) {
            return false;
        }
        int len = token.length();
        if (len < MIN_TOKEN_LENGTH || len > MAX_TOKEN_LENGTH) {
            return false;
        }
        for (int i = 0; i < len; i++) {
            char ch = token.charAt(i);
            boolean ok = (ch >= 'A' && ch <= 'Z')
                    || (ch >= 'a' && ch <= 'z')
                    || (ch >= '0' && ch <= '9')
                    || ch == '-'
                    || ch == '_';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static String extractFromUriIfPresent(String trimmed) {
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("flowgym://") && !lower.startsWith("https://")
                && !lower.startsWith("http://")) {
            return trimmed;
        }
        int fragmentIdx = trimmed.indexOf('#');
        String withoutFragment = fragmentIdx >= 0 ? trimmed.substring(0, fragmentIdx) : trimmed;
        int queryIdx = withoutFragment.indexOf('?');
        String cleanPath = queryIdx >= 0 ? withoutFragment.substring(0, queryIdx) : withoutFragment;
        while (cleanPath.endsWith("/")) {
            cleanPath = cleanPath.substring(0, cleanPath.length() - 1);
        }
        if (lower.startsWith("flowgym://")) {
            // Accepted forms: flowgym://share/{code} or flowgym://s/{code}
            String rest = cleanPath.substring("flowgym://".length());
            int slash = rest.indexOf('/');
            if (slash <= 0 || slash == rest.length() - 1) {
                return null;
            }
            String host = rest.substring(0, slash).toLowerCase(Locale.ROOT);
            if (!"share".equals(host) && !"s".equals(host)) {
                return null;
            }
            String segment = rest.substring(slash + 1);
            return segment.indexOf('/') >= 0 ? null : segment;
        }
        // HTTP/HTTPS URL: must end with /s/{code} or /shares/{code}
        int schemeEnd = cleanPath.indexOf("://");
        int firstSlash = cleanPath.indexOf('/', schemeEnd + 3);
        if (firstSlash < 0) {
            return null;
        }
        String path = cleanPath.substring(firstSlash);
        if (path.startsWith("/s/")) {
            String segment = path.substring("/s/".length());
            return segment.indexOf('/') >= 0 ? null : segment;
        }
        if (path.startsWith("/shares/")) {
            String segment = path.substring("/shares/".length());
            return segment.indexOf('/') >= 0 ? null : segment;
        }
        return null;
    }

    private static String stripSeparators(String input) {
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);
            if (ch != '-' && ch != ' ') {
                sb.append(ch);
            }
        }
        return sb.toString();
    }
}
