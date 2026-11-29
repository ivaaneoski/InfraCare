package com.infracare.api.ticket.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "ticket_incident")
public class TicketIncidentEntity {

    @EmbeddedId private Id id;

    protected TicketIncidentEntity() {}

    public TicketIncidentEntity(UUID ticketId, UUID incidentId) {
        this.id = new Id(ticketId, incidentId);
    }

    public Id getId() {
        return id;
    }

    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "ticket_id", nullable = false)
        private UUID ticketId;

        @Column(name = "incident_id", nullable = false)
        private UUID incidentId;

        protected Id() {}

        public Id(UUID ticketId, UUID incidentId) {
            this.ticketId = ticketId;
            this.incidentId = incidentId;
        }

        public UUID getTicketId() {
            return ticketId;
        }

        public UUID getIncidentId() {
            return incidentId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Id other)) return false;
            return Objects.equals(ticketId, other.ticketId)
                    && Objects.equals(incidentId, other.incidentId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(ticketId, incidentId);
        }
    }
}
