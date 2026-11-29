package com.infracare.api.inventory.persistence;

import com.infracare.contracts.Criticality;
import com.infracare.contracts.HealthCheckType;
import com.infracare.contracts.ServiceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "service")
public class ServiceEntity {

    @Id private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "asset_id")
    private UUID assetId;

    @Column(name = "service_key", nullable = false, length = 64)
    private String serviceKey;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_type", nullable = false, length = 16)
    private ServiceType serviceType;

    @Column(name = "environment", nullable = false, length = 32)
    private String environment;

    @Column(name = "endpoint", length = 512)
    private String endpoint;

    @Enumerated(EnumType.STRING)
    @Column(name = "health_check_type", nullable = false, length = 16)
    private HealthCheckType healthCheckType;

    @Column(name = "health_check_target", length = 512)
    private String healthCheckTarget;

    @Column(name = "container_ref", length = 128)
    private String containerRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "criticality", nullable = false, length = 16)
    private Criticality criticality;

    @Column(name = "owner_team", length = 128)
    private String ownerTeam;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "tags", nullable = false, columnDefinition = "text[]")
    private List<String> tags;

    @Column(name = "description")
    private String description;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ServiceEntity() {}

    public ServiceEntity(
            UUID id,
            UUID customerId,
            UUID assetId,
            String serviceKey,
            String name,
            ServiceType serviceType,
            String environment,
            String endpoint,
            HealthCheckType healthCheckType,
            String healthCheckTarget,
            String containerRef,
            Criticality criticality,
            String ownerTeam,
            List<String> tags,
            String description,
            String status,
            Instant now) {
        this.id = id;
        this.customerId = customerId;
        this.assetId = assetId;
        this.serviceKey = serviceKey;
        this.name = name;
        this.serviceType = serviceType;
        this.environment = environment;
        this.endpoint = endpoint;
        this.healthCheckType = healthCheckType;
        this.healthCheckTarget = healthCheckTarget;
        this.containerRef = containerRef;
        this.criticality = criticality;
        this.ownerTeam = ownerTeam;
        this.tags = tags == null ? List.of() : List.copyOf(tags);
        this.description = description;
        this.status = status;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getAssetId() {
        return assetId;
    }

    public String getServiceKey() {
        return serviceKey;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ServiceType getServiceType() {
        return serviceType;
    }

    public String getEnvironment() {
        return environment;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public HealthCheckType getHealthCheckType() {
        return healthCheckType;
    }

    public void setHealthCheckType(HealthCheckType healthCheckType) {
        this.healthCheckType = healthCheckType;
    }

    public String getHealthCheckTarget() {
        return healthCheckTarget;
    }

    public void setHealthCheckTarget(String healthCheckTarget) {
        this.healthCheckTarget = healthCheckTarget;
    }

    public String getContainerRef() {
        return containerRef;
    }

    public Criticality getCriticality() {
        return criticality;
    }

    public void setCriticality(Criticality criticality) {
        this.criticality = criticality;
    }

    public String getOwnerTeam() {
        return ownerTeam;
    }

    public void setOwnerTeam(String ownerTeam) {
        this.ownerTeam = ownerTeam;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags == null ? List.of() : List.copyOf(tags);
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
