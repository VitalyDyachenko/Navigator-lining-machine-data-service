package ru.ccfit.nsu.navigator.analystservice.entity.work;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Автоматическая привязка конвертера ко всем JPA-полям типа WorkStatus
@Converter(autoApply = true)
public class WorkStatusConverter implements AttributeConverter<WorkStatus, String> {

	// Преобразование значения перечисления в строковое представление для колонки БД
	@Override
	public String convertToDatabaseColumn(WorkStatus attribute) {
		if (attribute == null) {
			return null;
		}
		return attribute.getDbValue();
	}

	// Преобразование строкового значения из колонки БД в элемент перечисления
	@Override
	public WorkStatus convertToEntityAttribute(String dbData) {
		if (dbData == null) {
			return null;
		}
		return WorkStatus.fromDbValue(dbData);
	}
}