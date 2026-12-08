package ru.ccfit.nsu.navigator.analystservice.entity.work;

// Статус обработки работы в таблице works
public enum WorkStatus {
	ANALYZING("analyzing"),
	DONE("done"),
	ERROR("error");

	private final String dbValue;

	WorkStatus(String dbValue) {
		this.dbValue = dbValue;
	}

	public String getDbValue() {
		return dbValue;
	}

	// Поиск элемента перечисления по строковому значению из БД
	public static WorkStatus fromDbValue(String dbValue) {
		if (dbValue == null) {
			throw new IllegalArgumentException("Work status value cannot be null");
		}
		for (WorkStatus status : values()) {
			if (status.dbValue.equals(dbValue)) {
				return status;
			}
		}
		throw new IllegalArgumentException("Unknown work status: " + dbValue);
	}
}