package io.github.thiagojosetj.gym.identity.persistence;

import io.github.thiagojosetj.gym.identity.domain.AuthProvider;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserCredentialRepository extends JpaRepository<UserCredentialEntity, UUID> {

    Optional<UserCredentialEntity> findByUserIdAndProvider(UUID userId, AuthProvider provider);

    Optional<UserCredentialEntity> findByProviderAndProviderSubject(AuthProvider provider, String providerSubject);

    List<UserCredentialEntity> findAllByUserId(UUID userId);
}
