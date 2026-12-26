package com.incidentmind.incident;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface IncidentRepository extends JpaRepository<Incident, Long> {

    /** Every filter can be null. The entity graph loads the people with the same query. */
    @EntityGraph(attributePaths = {"reporter", "assignee", "outbreak"})
    @Query("""
            select i from Incident i
            where (:reporter is null or i.reporter.id = :reporter)
              and i.status in :statuses
              and (:team is null or i.team = :team)
              and (:unclear = false or i.team is null)
              and (:text = '' or i.title like concat('%', :text, '%'))
            order by i.id desc
            """)
    Page<Incident> search(UUID reporter, Collection<Incident.Status> statuses, Team team, boolean unclear, String text,
            Pageable page);

    @EntityGraph(attributePaths = {"reporter", "assignee", "outbreak"})
    List<Incident> findByStatusIn(Collection<Incident.Status> statuses);

    @EntityGraph(attributePaths = {"reporter", "assignee", "outbreak", "events", "events.author"})
    Optional<Incident> findWithEventsById(Long id);

    @EntityGraph(attributePaths = {"reporter", "outbreak"})
    List<Incident> findByStatusInAndCreatedAtAfterOrderById(Collection<Incident.Status> statuses, Instant time);

    /** Solved incidents are the memory of the service desk. The newest ones are enough. */
    @Query("""
            select new com.incidentmind.incident.IncidentService$Solved(i.id, i.title, i.solution, i.meaning)
            from Incident i
            where i.solution is not null and i.meaning is not null and i.resolvedAt is not null
            order by i.id desc
            """)
    List<IncidentService.Solved> findSolved(Limit limit);

    @Query("""
            select new com.incidentmind.incident.LateShares$TeamCount(i.team, count(i),
              sum(case when i.resolvedAt > i.dueAt then 1L else 0L end))
            from Incident i
            where i.resolvedAt > :since and i.team is not null
            group by i.team
            """)
    List<LateShares.TeamCount> countLate(Instant since);

    List<Incident> findByMeaningIsNull();

    @EntityGraph(attributePaths = "reporter")
    List<Incident> findByOutbreakId(Long outbreak);

    List<Incident> findByResolvedAtAfter(Instant time);
}
