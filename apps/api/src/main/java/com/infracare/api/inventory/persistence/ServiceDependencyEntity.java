package com.infracare.api.inventory.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(name = "service_dependency")
public class ServiceDependencyEntity {

    @EmbeddedId private Id id;

    protected ServiceDependencyEntity() {}

    public ServiceDependencyEntity(UUID serviceId, UUID dependsOnServiceId) {
        this.id = new Id(serviceId, dependsOnServiceId);
    }

    public Id getId() {
        return id;
    }

    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "service_id", nullable = false)
        private UUID serviceId;

        @Column(name = "depends_on_service_id", nullable = false)
        private UUID dependsOnServiceId;

        protected Id() {}

        public Id(UUID serviceId, UUID dependsOnServiceId) {
            this.serviceId = serviceId;
            this.dependsOnServiceId = dependsOnServiceId;
        }

        public UUID getServiceId() {
            return serviceId;
        }

        public UUID getDependsOnServiceId() {
            return dependsOnServiceId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Id other)) return false;
            return java.util.Objects.equals(serviceId, other.serviceId)
                    && java.util.Objects.equals(dependsOnServiceId, other.dependsOnServiceId);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(serviceId, dependsOnServiceId);
        }
    }
}
