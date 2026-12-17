package ru.ccfit.nsu.navigator.dataservice.repository.work;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import ru.ccfit.nsu.navigator.dataservice.dto.SortDirection;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.time.Instant;
import java.time.LocalDateTime;

// Пользовательский контракт выборки строк таблиц и статистики работ
public interface WorkRepositoryCustom {

	// Поиск страницы выполненных работ с опциональными границами периода, фильтрами и сортировкой по оценке
	Page<WorkSummaryResponse> findDoneWorkSummaries(
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive,
			String machineName,
			Long machineNumber,
			String peregonName,
			String trackNumber,
			SortDirection alignmentRmsMmSort,
			SortDirection levelRmsMmSort,
			Pageable pageable
	);

	// Поиск страницы статусов загруженных файлов работ с опциональными границами периода и фильтром по статусу
	Page<WorkFilesStatusResponse> findWorkFilesStatuses(
			Instant fromInclusive,
			Instant toExclusive,
			WorkStatus status,
			Pageable pageable
	);

	// Выборка агрегированной статистики и недельной разбивки для выполненных работ машины
	MachineStatisticsData findMachineStatistics(
			String machineName,
			Long machineNumber,
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive
	);
}