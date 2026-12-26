package com.personalfinance.repository;

import com.personalfinance.model.UserPreferences;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface UserPreferencesRepository extends JpaRepository<UserPreferences, Long> {
    @Modifying
    @Query(value = "INSERT INTO user_preferences (user_id) VALUES (:userId) ON CONFLICT (user_id) DO NOTHING",
            nativeQuery = true)
    void initialize(long userId);

    @Query(value = "SELECT initialize_categories(:userId)", nativeQuery = true)
    long initializeCategories(long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserPreferences> findByUserId(long userId);
}
