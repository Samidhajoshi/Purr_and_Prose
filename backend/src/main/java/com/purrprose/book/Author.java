package com.purrprose.book;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "authors")
public class Author {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    /** De-duplication key; see {@link TextNormalizer#author(String)}. */
    @Column(name = "normalized_name", nullable = false, unique = true)
    private String normalizedName;

    @Column(name = "open_library_key", length = 40, unique = true)
    private String openLibraryKey;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Author() {
    }

    public Author(String name) {
        this.name = name.trim();
        this.normalizedName = TextNormalizer.author(name);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getNormalizedName() {
        return normalizedName;
    }
}
