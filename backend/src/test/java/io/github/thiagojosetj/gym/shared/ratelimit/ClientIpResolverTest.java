package io.github.thiagojosetj.gym.shared.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClientIpResolverTest {

    @Test
    void ignoresForwardedForWhenTrustedProxiesIsEmptyOrPeerIsUntrusted() {
        ClientIpResolver emptyTrusted = new ClientIpResolver(List.of());
        MockHttpServletRequest req1 = new MockHttpServletRequest();
        req1.setRemoteAddr("198.51.100.10");
        req1.addHeader("X-Forwarded-For", "203.0.113.50");
        assertThat(emptyTrusted.resolve(req1)).isEqualTo("198.51.100.10");

        ClientIpResolver specificTrusted = new ClientIpResolver(List.of("10.0.0.0/8"));
        MockHttpServletRequest req2 = new MockHttpServletRequest();
        req2.setRemoteAddr("198.51.100.10");
        req2.addHeader("X-Forwarded-For", "203.0.113.50");
        assertThat(specificTrusted.resolve(req2)).isEqualTo("198.51.100.10");
    }

    @Test
    void walksRightToLeftFromTrustedProxyAndStopsAtFirstUntrustedClientIp() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("10.0.0.0/8", "172.16.0.0/12"));

        // Spoofed leftmost entry must be ignored because the rightmost untrusted hop is the real client
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("172.18.0.5");
        req.addHeader("X-Forwarded-For", "1.2.3.4, 203.0.113.77, 10.1.2.3");
        assertThat(resolver.resolve(req)).isEqualTo("203.0.113.77");

        // Multiple X-Forwarded-For header lines are also walked right-to-left
        MockHttpServletRequest multiHeader = new MockHttpServletRequest();
        multiHeader.setRemoteAddr("10.0.0.2");
        multiHeader.addHeader("X-Forwarded-For", "9.9.9.9");
        multiHeader.addHeader("X-Forwarded-For", "198.51.100.88, 172.16.0.9");
        assertThat(resolver.resolve(multiHeader)).isEqualTo("198.51.100.88");
    }

    @Test
    void failsClosedWhenTrustedProxySendsMalformedForwardedEntry() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("127.0.0.1", "10.0.0.0/8"));

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");
        req.addHeader("X-Forwarded-For", "203.0.113.10, bad-host-name, 10.0.0.5");
        assertThat(resolver.resolve(req)).isEqualTo("10.0.0.5");

        MockHttpServletRequest badFirstHop = new MockHttpServletRequest();
        badFirstHop.setRemoteAddr("127.0.0.1");
        badFirstHop.addHeader("X-Forwarded-For", "203.0.113.10, 999.999.999.999");
        assertThat(resolver.resolve(badFirstHop)).isEqualTo("127.0.0.1");
    }

    @Test
    void supportsIpv6ExactAndCidrRangesAndRejectsInvalidEntries() {
        ClientIpResolver ipv6Resolver = new ClientIpResolver(List.of("fd00::/8", "::1"));
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("fd12:3456:789a::1");
        req.addHeader("X-Forwarded-For", "2001:db8::42");
        assertThat(ipv6Resolver.resolve(req)).isEqualTo("2001:db8:0:0:0:0:0:42");

        assertThatThrownBy(() -> ClientIpResolver.validateTrustedProxy("proxy.internal"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ClientIpResolver.validateTrustedProxy("10.0.0.0/33"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ClientIpResolver.validateTrustedProxy("fd00::/129"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ClientIpResolver.validateTrustedProxy("10.0.0.1/abc"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
