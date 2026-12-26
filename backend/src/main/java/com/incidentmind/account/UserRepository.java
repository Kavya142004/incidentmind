package com.incidentmind.account;

import com.incidentmind.incident.Team;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    List<User> findByTeamAndIsActiveTrue(Team team);

    /** Empty filters show everybody. */
    @Query("""
            select u from User u
            where (u.email like concat('%', :text, '%') or u.fullName like concat('%', :text, '%'))
              and (:role is null or u.role = :role)
            order by u.createdAt desc
            """)
    Page<User> search(String text, User.Role role, Pageable page);
}
