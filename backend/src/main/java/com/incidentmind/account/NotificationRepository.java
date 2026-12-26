package com.incidentmind.account;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    @Query("""
            select n from Notification n
            where n.user.id = :user and (:unreadOnly = false or n.readAt is null)
            order by n.createdAt desc
            """)
    Page<Notification> of(UUID user, boolean unreadOnly, Pageable page);

    long countByUserIdAndReadAtIsNull(UUID user);

    @Modifying
    @Query("""
            update Notification n set n.readAt = :now
            where n.user.id = :user and n.readAt is null and (:id is null or n.id = :id)
            """)
    void markRead(UUID user, UUID id, Instant now);
}
