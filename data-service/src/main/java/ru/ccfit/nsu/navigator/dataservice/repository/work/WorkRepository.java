package ru.ccfit.nsu.navigator.dataservice.repository.work;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.ccfit.nsu.navigator.dataservice.entity.work.Work;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.util.List;
import java.util.Optional;

// Репозиторий сущности Work и простых выборок без зависимости от DTO
public interface WorkRepository extends JpaRepository<Work, Long> {

	// Выборка статуса, описания и RMS-оценок работы без загрузки связанных сущностей
	@Query("""
			SELECT new ru.ccfit.nsu.navigator.dataservice.repository.work.WorkEvaluationData(
				w.status,
				w.statusDescription,
				w.alignmentRmsMm,
				w.levelRmsMm
			)
			FROM Work w
			WHERE w.id = :id
			""")
	Optional<WorkEvaluationData> findEvaluationById(@Param("id") Long id);

	// Проверка наличия у машины хотя бы одной работы с заданным статусом
	boolean existsByMachine_NameAndMachine_NumberAndStatus(
			String machineName,
			Long machineNumber,
			WorkStatus status
	);

	// Выборка отсортированного списка уникальных пар перегона и номера пути по статусу работы
	@Query("""
			SELECT DISTINCT new ru.ccfit.nsu.navigator.dataservice.repository.work.TrackSummaryData(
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
	List<TrackSummaryData> findDistinctDoneWorkTracks(@Param("status") WorkStatus status);
}