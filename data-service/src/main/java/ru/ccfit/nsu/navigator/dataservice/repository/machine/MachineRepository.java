package ru.ccfit.nsu.navigator.dataservice.repository.machine;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.Machine;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.MachineId;

import java.util.List;

public interface MachineRepository extends JpaRepository<Machine, MachineId> {

    // Конкурентно-безопасная вставка новой машины по паре имени и номера
    @Modifying
    @Query(value = """
			INSERT INTO machine (name, number, type_id, single_cable_correction)
			VALUES (:name, :number, :typeId, :singleCableCorrection)
			ON CONFLICT (name, number)
			DO NOTHING
			""", nativeQuery = true)
    int insertIfMissing(
            @Param("name") String name,
            @Param("number") Long number,
            @Param("typeId") Short typeId,
            @Param("singleCableCorrection") boolean singleCableCorrection
    );

    // Выборка отсортированного списка пар названия и номера машин
    @Query("""
			SELECT new ru.ccfit.nsu.navigator.dataservice.dto.MachineSummaryResponse(
				m.name,
				m.number
			)
			FROM Machine m
			ORDER BY m.name ASC, m.number ASC
			""")
    List<MachineSummaryResponse> findAllSummaries();
}