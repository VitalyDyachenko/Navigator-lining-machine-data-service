package ru.ccfit.nsu.navigator.dataservice.repository.work;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.Work;

import java.util.Optional;

public interface WorkRepository extends JpaRepository<Work, Long>, WorkRepositoryCustom {
	// Выборка статуса, описания и оценки работы без загрузки связанных сущностей
	@Query("""
			SELECT new ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse(
				w.status,
				w.statusDescription,
				w.mark
			)
			FROM Work w
			WHERE w.id = :id
			""")
	Optional<WorkEvaluationResponse> findEvaluationById(@Param("id") Long id);
}