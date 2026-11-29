package com.infracare.api.incident.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "saved_filter")
public class SavedFilterEntity {

    @Id private UUID id;

    @Column(name = "owner_id")
    private UUID ownerId;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "definition", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> definition;

    @Column(name = "is_system", nullable = false)
    private boolean systemFilter;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SavedFilterEntity() {}

    public SavedFilterEntity(
            UUID id,
            UUID ownerId,
            String name,
            Map<String, Object> definition,
            boolean systemFilter,
            Instant createdAt) {
        this.id = id;
        this.ownerId = ownerId;
        this.name = name;
        this.definition = definition;
        this.systemFilter = systemFilter;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getName() {
        return name;
    }

    public Map<String, Object> getDefinition() {
        return definition;
    }

    public boolean isSystemFilter() {
        return systemFilter;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
