package com.incidentmind.account;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @EntityGraph(attributePaths = "actor") // one query instead of one per row
    @Query("""
            select a from AuditLog a
            where a.action like concat('%', :text, '%') or a.target like concat('%', :text, '%')
            order by a.id desc
            """)
    Page<AuditLog> search(String text, Pageable page);
}
