package com.purrprose.preference;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserPreferencesRepository extends JpaRepository<UserPreferences, Long> {

    // The primary key is the user id (shared key), so findById(userId) is the lookup.
    default Optional<UserPreferences> findByUserId(Long userId) {
        return findById(userId);
    }
}
