package ru.ccfit.nsu.navigator.dataservice.repository.work;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.TrackSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.Work;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.util.List;
import java.util.Optional;

public interface WorkRepository extends JpaRepository<Work, Long>, WorkRepositoryCustom {
	// Выборка статуса, описания и оценок работы без загрузки связанных сущностей
	@Query("""
			SELECT new ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse(
				w.status,
				w.statusDescription,
				w.alignmentRmsMm,
				w.levelRmsMm
			)
			FROM Work w
			WHERE w.id = :id
			""")
	Optional<WorkEvaluationResponse> findEvaluationById(@Param("id") Long id);

	// Проверка наличия у машины хотя бы одной работы с заданным статусом
	boolean existsByMachine_NameAndMachine_NumberAndStatus(
			String machineName,
			Long machineNumber,
			WorkStatus status
	);

	// Выборка отсортированного списка уникальных пар названия и номера машин по статусу работы
	@Query("""
			SELECT DISTINCT new ru.ccfit.nsu.navigator.dataservice.dto.MachineSummaryResponse(
				m.name,
				m.number
			)
			FROM Work w
			JOIN w.machine m
			WHERE w.status = :status
			ORDER BY m.name ASC, m.number ASC
			""")
	List<MachineSummaryResponse> findDistinctDoneWorkMachines(@Param("status") WorkStatus status);

	// Выборка отсортированного списка уникальных пар перегона и номера пути по статусу работы
	@Query("""
			SELECT DISTINCT new ru.ccfit.nsu.navigator.dataservice.dto.TrackSummaryResponse(
				p.name,
				w.trackNumber
			)
			FROM Work w
			JOIN w.peregon p
			WHERE w.status = :status
			  AND p.name IS NOT NULL
			  AND p.name <> ''
			ORDER BY p.name ASC, w.trackNumber ASC
			""")
	List<TrackSummaryResponse> findDistinctDoneWorkTracks(@Param("status") WorkStatus status);
}