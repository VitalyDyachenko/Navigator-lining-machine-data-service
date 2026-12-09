package ru.ccfit.nsu.navigator.dataservice.repository.machine;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.Machine;

import java.util.List;
import java.util.Optional;

public interface MachineRepository extends JpaRepository<Machine, Long> {

    Optional<Machine> findByNumberAndNameAndTypeIdAndSingleCableCorrection(
            Long number,
            String name,
            Short typeId,
            boolean singleCableCorrection
    );

    @Modifying
    @Query(value = """
            INSERT INTO machine (number, name, type_id, single_cable_correction)
            VALUES (:number, :name, :typeId, :singleCableCorrection)
            ON CONFLICT ON CONSTRAINT uq_machine_identity
            DO NOTHING
            """, nativeQuery = true)
    int insertIfMissing(
            @Param("number") Long number,
            @Param("name") String name,
            @Param("typeId") Short typeId,
            @Param("singleCableCorrection") boolean singleCableCorrection
    );

    // Выборка отсортированного списка уникальных названий машин
    @Query("""
            SELECT DISTINCT m.name
            FROM Machine m
            WHERE m.name IS NOT NULL AND m.name <> ''
            ORDER BY m.name
            """)
    List<String> findDistinctNames();
}