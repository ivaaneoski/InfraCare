package com.infracare.api.ticket.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketNoteRepository extends JpaRepository<TicketNoteEntity, UUID> {
    List<TicketNoteEntity> findByTicketIdOrderByCreatedAtAsc(UUID ticketId);
}
