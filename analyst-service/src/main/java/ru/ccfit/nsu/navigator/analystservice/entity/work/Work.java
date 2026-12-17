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

	public boolean isPendingAnalysis() {
		return status == WorkStatus.ANALYZING;
	}

	// Завершение анализа с сохранением двух оценок
	public void completeAnalysis(
			BigDecimal alignmentRmsMm,
			BigDecimal levelRmsMm
	) {
		if (!isPendingAnalysis()) {
			throw new IllegalStateException(
					"Work must be in analyzing status to complete"
			);
		}

		if (alignmentRmsMm == null && levelRmsMm == null) {
			throw new IllegalArgumentException(
					"At least one RMS result must be present"
			);
		}

		BigDecimal alignment = normalizeRms(alignmentRmsMm);
		BigDecimal level = normalizeRms(levelRmsMm);

		this.alignmentRmsMm = alignment;
		this.levelRmsMm = level;
		this.mark = selectWorstRms(alignment, level);

		this.status = WorkStatus.DONE;
		this.statusDescription = null;
	}

	// Проверка и округление RMS
	private static BigDecimal normalizeRms(BigDecimal rms) {
		if (rms == null) {
			return null;
		}

		if (rms.signum() < 0) {
			throw new IllegalArgumentException(
					"RMS must not be negative"
			);
		}

		BigDecimal normalized = rms.setScale(
				4, RoundingMode.HALF_UP
		);

		if (normalized.precision() > 12) {
			throw new IllegalArgumentException(
					"RMS exceeds database precision"
			);
		}

		return normalized;
	}

	// Временная общая оценка по худшему показателю
	private static BigDecimal selectWorstRms(
			BigDecimal alignment,
			BigDecimal level
	) {
		if (alignment == null) {
			return level;
		}

		if (level == null) {
			return alignment;
		}

		return alignment.max(level);
	}

	// Перевод работы в ошибочное состояние
	public void failAnalysis(String statusDescription) {
		if (!isPendingAnalysis()) {
			throw new IllegalStateException(
					"Work must be in analyzing status to fail"
			);
		}

		if (statusDescription == null || statusDescription.isBlank()) {
			throw new IllegalArgumentException(
					"Status description must not be blank when status is error"
			);
		}

		this.status = WorkStatus.ERROR;
		this.mark = null;
		this.alignmentRmsMm = null;
		this.levelRmsMm = null;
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

	public BigDecimal getAlignmentRmsMm() {
		return alignmentRmsMm;
	}

	public BigDecimal getLevelRmsMm() {
		return levelRmsMm;
	}

	public String getStatusDescription() {
		return statusDescription;
	}
}