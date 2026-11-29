package com.infracare.api.ticket.persistence;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface KnowledgeArticleRepository extends JpaRepository<KnowledgeArticleEntity, UUID> {

    Page<KnowledgeArticleEntity> findAllByOrderByUpdatedAtDesc(Pageable pageable);

    @Query(
            value =
                    """
                    SELECT * FROM knowledge_article
                    WHERE search_vector @@ plainto_tsquery('english', :q)
                       OR LOWER(title) LIKE LOWER(CONCAT('%', :q, '%'))
                    ORDER BY updated_at DESC
                    """,
            countQuery =
                    """
                    SELECT count(*) FROM knowledge_article
                    WHERE search_vector @@ plainto_tsquery('english', :q)
                       OR LOWER(title) LIKE LOWER(CONCAT('%', :q, '%'))
                    """,
            nativeQuery = true)
    Page<KnowledgeArticleEntity> fullTextSearch(@Param("q") String query, Pageable pageable);
}
