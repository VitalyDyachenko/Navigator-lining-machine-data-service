package ru.ccfit.nsu.navigator.dataservice.repository.railway;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.ccfit.nsu.navigator.dataservice.entity.railway.Peregon;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.util.List;
import java.util.Optional;

public interface PeregonRepository extends JpaRepository<Peregon, Long> {

    Optional<Peregon> findByDirection_IdAndSourceId(Long directionId, int sourceId);

    // Выборка отсортированного списка уникальных названий перегонов по статусу работы
    @Query("""
            SELECT DISTINCT p.name
            FROM Work w
            JOIN w.peregon p
            WHERE w.status = :status
              AND p.name IS NOT NULL
              AND p.name <> ''
            ORDER BY p.name ASC
            """)
    List<String> findDistinctNamesByWorkStatus(@Param("status") WorkStatus status);
}