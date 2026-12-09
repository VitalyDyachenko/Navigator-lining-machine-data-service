package ru.ccfit.nsu.navigator.dataservice.repository.railway;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.ccfit.nsu.navigator.dataservice.entity.railway.Direction;

import java.util.List;
import java.util.Optional;

public interface DirectionRepository extends JpaRepository<Direction, Long> {

    Optional<Direction> findByRailway_IdAndSourceId(Long railwayId, int sourceId);

    @Query("""
            SELECT DISTINCT d.name
            FROM Direction d
            WHERE d.name IS NOT NULL AND d.name <> ''
            ORDER BY d.name
            """)
    List<String> findDistinctNames();

}