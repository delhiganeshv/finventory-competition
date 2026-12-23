package com.personalfinance.service;

import com.personalfinance.model.User;
import com.personalfinance.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserIdentityService {
    private final UserRepository users;

    public UserIdentityService(UserRepository users) {
        this.users = users;
    }

    @Transactional
    public User provision(String provider, String subject, String displayName, String email) {
        users.upsert(provider, subject, displayName, email);
        return find(provider, subject);
    }

    @Transactional(readOnly = true)
    public User find(String provider, String subject) {
        return users.findByIdentityProviderAndProviderSubject(provider, subject)
                .orElseThrow(() -> new IllegalStateException("Authenticated identity is unavailable."));
    }
}
