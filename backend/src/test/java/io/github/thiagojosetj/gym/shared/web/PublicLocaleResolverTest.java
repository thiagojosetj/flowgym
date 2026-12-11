package io.github.thiagojosetj.gym.shared.web;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class PublicLocaleResolverTest {

    @Test
    void defaultsToPortugueseWhenHeaderOrRequestIsMissing() {
        assertThat(PublicLocaleResolver.prefersEnglish((MockHttpServletRequest) null)).isFalse();
        assertThat(PublicLocaleResolver.prefersEnglish((String) null)).isFalse();
        assertThat(PublicLocaleResolver.prefersEnglish("   ")).isFalse();
        assertThat(PublicLocaleResolver.prefersEnglish(new MockHttpServletRequest())).isFalse();
    }

    @Test
    void honorsWeightedOrderBetweenEnglishAndPortuguese() {
        assertThat(PublicLocaleResolver.prefersEnglish("en")).isTrue();
        assertThat(PublicLocaleResolver.prefersEnglish("en-US,en;q=0.9")).isTrue();
        assertThat(PublicLocaleResolver.prefersEnglish("fr-FR,en;q=0.8,pt-BR;q=0.5")).isTrue();

        assertThat(PublicLocaleResolver.prefersEnglish("pt-BR,pt;q=0.9,en-US;q=0.8")).isFalse();
        assertThat(PublicLocaleResolver.prefersEnglish("es-ES,fr;q=0.9")).isFalse();

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "en-GB,en;q=0.9,pt-BR;q=0.7");
        assertThat(PublicLocaleResolver.prefersEnglish(request)).isTrue();
    }

    @Test
    void ignoresZeroWeightRangesAndMalformedHeadersSafely() {
        assertThat(PublicLocaleResolver.prefersEnglish("en;q=0")).isFalse();
        assertThat(PublicLocaleResolver.prefersEnglish("pt;q=0, en;q=0.5")).isTrue();
        assertThat(PublicLocaleResolver.prefersEnglish(";;;invalid")).isFalse();
        assertThat(PublicLocaleResolver.prefersEnglish("en;q=abc")).isFalse();
    }
}
