package ru.ccfit.nsu.navigator.dataservice.repository.machine;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.Machine;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.MachineId;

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
}