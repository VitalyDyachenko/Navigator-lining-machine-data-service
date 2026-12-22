package ru.ccfit.nsu.navigator.dataservice.repository.work;

// Проекция метаданных комплекта файлов работы из слоя хранения
public record WorkFilesInfoData(
		Long id,
		String filename
) {}