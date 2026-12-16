package ru.ccfit.nsu.navigator.analystservice.entity.work;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

// Сущность работы для обновления статуса и результата анализа
@Entity
@Table(name = "works")
public class Work {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "upload_time", nullable = false)
	private Instant uploadTime;

	@Column(name = "status", nullable = false, length = 16)
	private WorkStatus status;

	@Column(name = "mark", precision = 12, scale = 4)
	private BigDecimal mark;

	@Column(name = "alignment_rms_mm", precision = 12, scale = 4)
	private BigDecimal alignmentRmsMm;

	@Column(name = "level_rms_mm", precision = 12, scale = 4)
	private BigDecimal levelRmsMm;

	@Column(name = "status_description", columnDefinition = "text")
	private String statusDescription;

	protected Work() {
	}

	// Создание объекта работы в состоянии анализа
	public static Work createPending() {
		Work work = new Work();
		work.status = WorkStatus.ANALYZING;
		work.uploadTime = Instant.now();
		return work;
	}

	// Проверка нахождения работы в ожидании результата анализа
	public boolean isPendingAnalysis() {
		return status == WorkStatus.ANALYZING;
	}

	// Перевод работы в завершённое состояние с фиксацией оценки
	public void completeAnalysis(BigDecimal mark) {
		if (!isPendingAnalysis()) {
			throw new IllegalStateException("Work must be in analyzing status to complete");
		}
		if (mark == null) {
			throw new IllegalArgumentException("Mark must not be null when status is done");
		}
		if (mark.compareTo(BigDecimal.ZERO) < 0 || mark.compareTo(MAX_MARK) > 0) {
			throw new IllegalArgumentException("Mark must be between 0.00 and 10.00");
		}
		this.status = WorkStatus.DONE;
		this.mark = mark.setScale(2, RoundingMode.HALF_UP);
		this.statusDescription = null;
	}

	// Перевод работы в ошибочное состояние с описанием причины
	public void failAnalysis(String statusDescription) {
		if (!isPendingAnalysis()) {
			throw new IllegalStateException("Work must be in analyzing status to fail");
		}
		if (statusDescription == null || statusDescription.isBlank()) {
			throw new IllegalArgumentException("Status description must not be blank when status is error");
		}
		this.status = WorkStatus.ERROR;
		this.mark = null;
		this.statusDescription = statusDescription;
	}

	public Long getId() {
		return id;
	}

	public Instant getUploadTime() {
		return uploadTime;
	}

	public WorkStatus getStatus() {
		return status;
	}

	public BigDecimal getMark() {
		return mark;
	}

	public String getStatusDescription() {
		return statusDescription;
	}
}