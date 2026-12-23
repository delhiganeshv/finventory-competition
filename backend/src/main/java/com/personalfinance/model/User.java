package com.personalfinance.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String identityProvider;

    @Column(nullable = false, length = 255)
    private String providerSubject;

    @Column(nullable = false, length = 255)
    private String displayName;

    @Column(length = 320)
    private String email;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected User() {
    }

    public Long getId() {
        return id;
    }
    public String getDisplayName() {
        return displayName;
    }
    public String getEmail() {
        return email;
    }
}
