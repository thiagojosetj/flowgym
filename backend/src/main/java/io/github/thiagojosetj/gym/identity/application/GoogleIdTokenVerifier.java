package io.github.thiagojosetj.gym.identity.application;

import io.github.thiagojosetj.gym.identity.domain.GoogleIdentity;

public interface GoogleIdTokenVerifier {

    GoogleIdentity verify(String rawIdToken);
}
