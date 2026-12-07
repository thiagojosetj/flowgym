package io.github.thiagojosetj.gym.shared.ratelimit;

import jakarta.servlet.http.HttpServletRequest;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Resolves the effective client IP for rate limiting using an explicit trusted-proxy policy.
 *
 * <p>When {@code trustedProxies} is empty or the immediate peer ({@code request.getRemoteAddr()})
 * is not in {@code trustedProxies}, any {@code X-Forwarded-For} header is ignored completely.
 * When the immediate peer IS a trusted proxy, {@code X-Forwarded-For} entries are walked from
 * right to left, stopping at the first valid IP literal that is not itself a trusted proxy (fail-closed
 * on malformed entries).
 */
public final class ClientIpResolver {

    private static final Pattern IPV4_LITERAL =
            Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");
    private static final Pattern IPV6_CHARS = Pattern.compile("^[0-9a-fA-F:.]{2,64}$");

    private final List<CidrRange> trustedRanges;

    public ClientIpResolver(List<String> trustedProxies) {
        if (trustedProxies == null || trustedProxies.isEmpty()) {
            this.trustedRanges = Collections.emptyList();
        } else {
            List<CidrRange> parsed = new ArrayList<>(trustedProxies.size());
            for (String entry : trustedProxies) {
                parsed.add(parseCidr(entry));
            }
            this.trustedRanges = Collections.unmodifiableList(parsed);
        }
    }

    /** Validates a single trusted-proxy IP or CIDR string without performing DNS lookups. */
    public static void validateTrustedProxy(String entry) {
        parseCidr(entry);
    }

    public String resolve(HttpServletRequest request) {
        String remoteRaw = request.getRemoteAddr();
        ParsedIp remote = parseIpLiteral(remoteRaw);
        String current = remote != null ? remote.canonical() : "unknown";

        if (remote == null || trustedRanges.isEmpty() || !isTrusted(remote.bytes())) {
            return current;
        }

        List<String> forwardedEntries = collectForwardedEntries(request);
        for (int i = forwardedEntries.size() - 1; i >= 0; i--) {
            ParsedIp hop = parseIpLiteral(forwardedEntries.get(i));
            if (hop == null) {
                // Fail-closed: stop before any forged/unparseable value further to the left.
                return current;
            }
            current = hop.canonical();
            if (!isTrusted(hop.bytes())) {
                return current;
            }
        }
        return current;
    }

    private boolean isTrusted(byte[] candidate) {
        for (CidrRange range : trustedRanges) {
            if (range.matches(candidate)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> collectForwardedEntries(HttpServletRequest request) {
        Enumeration<String> headers = request.getHeaders("X-Forwarded-For");
        if (headers == null) {
            return Collections.emptyList();
        }
        List<String> entries = new ArrayList<>();
        while (headers.hasMoreElements()) {
            String headerValue = headers.nextElement();
            if (headerValue == null) {
                continue;
            }
            String[] parts = headerValue.split(",", -1);
            for (String part : parts) {
                entries.add(part.trim());
            }
        }
        return entries;
    }

    private static CidrRange parseCidr(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "flowgym.rate-limit.trusted-proxies entries must not be blank.");
        }
        String trimmed = raw.trim();
        int slash = trimmed.indexOf('/');
        if (slash < 0) {
            ParsedIp ip = parseIpLiteral(trimmed);
            if (ip == null) {
                throw new IllegalArgumentException(
                        "Invalid IP/CIDR in flowgym.rate-limit.trusted-proxies: " + trimmed);
            }
            return new CidrRange(ip.bytes(), ip.bytes().length * 8);
        }
        if (trimmed.indexOf('/', slash + 1) >= 0) {
            throw new IllegalArgumentException(
                    "Invalid CIDR in flowgym.rate-limit.trusted-proxies: " + trimmed);
        }
        String ipPart = trimmed.substring(0, slash).trim();
        String prefixPart = trimmed.substring(slash + 1).trim();
        ParsedIp ip = parseIpLiteral(ipPart);
        if (ip == null || prefixPart.isEmpty()) {
            throw new IllegalArgumentException(
                    "Invalid CIDR in flowgym.rate-limit.trusted-proxies: " + trimmed);
        }
        int prefixLength;
        try {
            prefixLength = Integer.parseInt(prefixPart);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(
                    "Invalid CIDR prefix length in flowgym.rate-limit.trusted-proxies: " + trimmed, ex);
        }
        int maxBits = ip.bytes().length * 8;
        if (prefixLength < 0 || prefixLength > maxBits) {
            throw new IllegalArgumentException(
                    "CIDR prefix out of range (0.." + maxBits + ") in flowgym.rate-limit.trusted-proxies: "
                            + trimmed);
        }
        return new CidrRange(ip.bytes(), prefixLength);
    }

    private static ParsedIp parseIpLiteral(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        var ipv4Matcher = IPV4_LITERAL.matcher(trimmed);
        if (ipv4Matcher.matches()) {
            byte[] bytes = new byte[4];
            for (int i = 0; i < 4; i++) {
                int octet;
                try {
                    octet = Integer.parseInt(ipv4Matcher.group(i + 1));
                } catch (NumberFormatException ex) {
                    return null;
                }
                if (octet < 0 || octet > 255) {
                    return null;
                }
                bytes[i] = (byte) octet;
            }
            try {
                InetAddress addr = InetAddress.getByAddress(bytes);
                return new ParsedIp(addr.getAddress(), addr.getHostAddress());
            } catch (UnknownHostException ex) {
                return null;
            }
        }
        if (trimmed.indexOf(':') >= 0 && IPV6_CHARS.matcher(trimmed).matches()) {
            try {
                // Only called after verifying IPv6 character syntax with ':', so no DNS lookup occurs.
                InetAddress addr = InetAddress.getByName(trimmed);
                return new ParsedIp(addr.getAddress(), addr.getHostAddress());
            } catch (UnknownHostException ex) {
                return null;
            }
        }
        return null;
    }

    private record ParsedIp(byte[] bytes, String canonical) {
    }

    private record CidrRange(byte[] network, int prefixLength) {

        boolean matches(byte[] candidate) {
            if (candidate.length != network.length) {
                return false;
            }
            int fullBytes = prefixLength / 8;
            for (int i = 0; i < fullBytes; i++) {
                if (candidate[i] != network[i]) {
                    return false;
                }
            }
            int remainingBits = prefixLength % 8;
            if (remainingBits == 0) {
                return true;
            }
            int mask = (0xFF << (8 - remainingBits)) & 0xFF;
            return (candidate[fullBytes] & mask) == (network[fullBytes] & mask);
        }
    }
}
