package com.personalfinance.repository;

import com.personalfinance.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByIdentityProviderAndProviderSubject(String provider, String subject);

    @Modifying(clearAutomatically = true)
    @Query(value = """
            INSERT INTO users (identity_provider, provider_subject, display_name, email)
            VALUES (:provider, :subject, :displayName, :email)
            ON CONFLICT (identity_provider, provider_subject) DO UPDATE
            SET display_name = EXCLUDED.display_name, email = EXCLUDED.email,
                updated_at = CURRENT_TIMESTAMP
            """, nativeQuery = true)
    void upsert(String provider, String subject, String displayName, String email);
}
