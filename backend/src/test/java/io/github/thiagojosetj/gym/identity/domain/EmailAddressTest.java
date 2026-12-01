package io.github.thiagojosetj.gym.identity.domain;

import io.github.thiagojosetj.gym.shared.domain.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmailAddressTest {

    @Test
    void trimsAndNormalizesToLowerCaseRoot() {
        EmailAddress parsed = EmailAddress.parse("  Thiago.User+Gym@Example.COM ");

        assertThat(parsed.raw()).isEqualTo("Thiago.User+Gym@Example.COM");
        assertThat(parsed.normalized()).isEqualTo("thiago.user+gym@example.com");
    }

    @Test
    void rejectsBlankMissingDomainAndOverlongEmails() {
        assertThatThrownBy(() -> EmailAddress.parse(null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> EmailAddress.parse("   ")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> EmailAddress.parse("not-an-email")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> EmailAddress.parse("user@localhost")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> EmailAddress.parse(".leading@example.com")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> EmailAddress.parse("two..dots@example.com")).isInstanceOf(DomainException.class);

        String tooLong = "a".repeat(250) + "@example.com";
        assertThatThrownBy(() -> EmailAddress.parse(tooLong)).isInstanceOf(DomainException.class);
    }
}
