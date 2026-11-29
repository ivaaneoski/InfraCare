package com.infracare.api.ticket.persistence;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupportTicketRepository
        extends JpaRepository<SupportTicketEntity, UUID>,
                JpaSpecificationExecutor<SupportTicketEntity> {

    @Query(value = "SELECT nextval('ticket_ref_seq')", nativeQuery = true)
    long nextReferenceNumber();

    @Query(
            value =
                    """
                    SELECT * FROM support_ticket
                    WHERE search_vector @@ plainto_tsquery('english', :q)
                       OR LOWER(reference) LIKE LOWER(CONCAT('%', :q, '%'))
                    ORDER BY updated_at DESC
                    """,
            countQuery =
                    """
                    SELECT count(*) FROM support_ticket
                    WHERE search_vector @@ plainto_tsquery('english', :q)
                       OR LOWER(reference) LIKE LOWER(CONCAT('%', :q, '%'))
                    """,
            nativeQuery = true)
    Page<SupportTicketEntity> fullTextSearch(@Param("q") String query, Pageable pageable);
}
