package ru.ccfit.nsu.navigator.dataservice.repository.work;

import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.time.Instant;

// Проекция строки таблицы статусов загрузки файлов из слоя хранения
public record WorkFilesStatusData(
		Instant uploadTime,
		Long id,
		String filename,
		WorkStatus status,
		String statusDescription
) {}