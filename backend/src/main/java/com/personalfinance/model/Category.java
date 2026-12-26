package com.personalfinance.model;

import com.personalfinance.enums.CategoryType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "categories")
public class Category {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long userId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private CategoryType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Category parent;

    private String icon;
    private String color;

    @Column(nullable = false)
    private boolean archived;

    @Version
    private long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    protected Category() {
    }

    public Category(Long userId, String name, CategoryType type, Category parent) {
        this(userId, name, type, parent, null, null);
    }

    public Category(Long userId, String name, CategoryType type, Category parent, String icon, String color) {
        this.userId = userId;
        this.type = type;
        edit(name, parent, icon, color);
    }

    public void edit(String name, Category parent, String icon, String color) {
        this.name = name;
        this.parent = parent;
        this.icon = icon;
        this.color = color;
    }

    public void setArchived(boolean archived) { this.archived = archived; }
    public String getIcon() { return icon; }
    public String getColor() { return color; }
    public String getName() { return name; }
    public CategoryType getType() { return type; }
    public Category getParent() { return parent; }
    public boolean isArchived() { return archived; }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
