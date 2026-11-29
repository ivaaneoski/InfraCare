package com.infracare.api.ticket.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketIncidentRepository
        extends JpaRepository<TicketIncidentEntity, TicketIncidentEntity.Id> {

    List<TicketIncidentEntity> findByIdTicketId(UUID ticketId);

    List<TicketIncidentEntity> findByIdIncidentId(UUID incidentId);
}
