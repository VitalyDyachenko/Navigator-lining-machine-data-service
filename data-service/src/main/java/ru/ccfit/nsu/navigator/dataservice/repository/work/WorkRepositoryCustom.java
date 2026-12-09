package ru.ccfit.nsu.navigator.dataservice.repository.work;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import ru.ccfit.nsu.navigator.dataservice.dto.MarkSortDirection;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;

import java.time.LocalDateTime;

// Пользовательский контракт выборки строк таблицы работ с динамической фильтрацией, сортировкой и пагинацией
public interface WorkRepositoryCustom {

	// Поиск страницы выполненных работ с опциональными границами периода, фильтрами и сортировкой по оценке
	Page<WorkSummaryResponse> findDoneWorkSummaries(
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive,
			String machineName,
			String directionName,
			MarkSortDirection markSort,
			Pageable pageable
	);
}