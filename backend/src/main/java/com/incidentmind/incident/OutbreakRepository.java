package com.incidentmind.incident;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutbreakRepository extends JpaRepository<Outbreak, Long> {

    List<Outbreak> findTop20ByOrderByIdDesc();
}
