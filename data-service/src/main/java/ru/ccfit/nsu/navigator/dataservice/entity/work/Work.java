package ru.ccfit.nsu.navigator.dataservice.entity.work;

import jakarta.persistence.*;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.Machine;
import ru.ccfit.nsu.navigator.dataservice.entity.railway.MainTrack;
import ru.ccfit.nsu.navigator.dataservice.entity.railway.Peregon;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;

@Entity
@Table(name = "works")
public class Work {

    private static final BigDecimal MAX_MARK = new BigDecimal("10.00");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "track_number")
    private String trackNumber;

    @Column(name = "adm_code")
    private Short administrativeCode;

    @Column(name = "step_size_mm")
    private Integer stepSizeMm;

    @Column(name = "step_count")
    private Long stepCount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumns({
            @JoinColumn(name = "machine_name", referencedColumnName = "name", nullable = false),
            @JoinColumn(name = "machine_number", referencedColumnName = "number", nullable = false)
    })
    private Machine machine;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "main_track_id", nullable = false)
    private MainTrack mainTrack;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "peregon_id", nullable = false)
    private Peregon peregon;

    @Column(name = "upload_time", nullable = false)
    private Instant uploadTime;

    @Column(name = "status", nullable = false, length = 16)
    private WorkStatus status;

    @Column(name = "mark", precision = 4, scale = 2)
    private BigDecimal mark;

    @Column(name = "status_description", columnDefinition = "text")
    private String statusDescription;

    protected Work() {
    }

    // Инициализация начального статуса анализа при создании работы
    public static Work createPending() {
        Work work = new Work();
        work.status = WorkStatus.ANALYZING;
        work.uploadTime = Instant.now();
        return work;
    }

    public void setMainTrack(MainTrack mainTrack) {
        this.mainTrack = mainTrack;
    }

    public void setPeregon(Peregon peregon) {
        this.peregon = peregon;
    }

    public void setMachine(Machine machine) {
        this.machine = machine;
    }

    public void setTrackInfo(
            String trackNumber,
            short administrativeCode
    ) {
        this.trackNumber = trackNumber;
        this.administrativeCode = administrativeCode;
    }

    public void setMeasurementInfo(
            int stepSizeMm,
            long stepCount
    ) {
        this.stepSizeMm = stepSizeMm;
        this.stepCount = stepCount;
    }

    // Перевод работы в завершённое состояние с фиксацией оценки
    public void completeAnalysis(BigDecimal mark) {
        if (mark == null) {
            throw new IllegalArgumentException("Mark must not be null when status is done");
        }
        if (mark.compareTo(BigDecimal.ZERO) < 0 || mark.compareTo(MAX_MARK) > 0) {
            throw new IllegalArgumentException("Mark must be between 0.00 and 10.00");
        }
        this.status = WorkStatus.DONE;
        this.mark = mark.setScale(2, RoundingMode.HALF_UP);
        this.statusDescription = null;
        this.alignmentRmsMm = alignment;
        this.levelRmsMm = level;
        this.mark = selectWorstRms(alignment, level);
    }

    // Перевод работы в ошибочное состояние с описанием причины
    public void failAnalysis(String statusDescription) {
        if (statusDescription == null || statusDescription.isBlank()) {
            throw new IllegalArgumentException("Status description must not be blank when status is error");
        }
        this.status = WorkStatus.ERROR;
        this.mark = null;
        this.statusDescription = statusDescription;
        this.mark = null;
        this.alignmentRmsMm = null;
        this.levelRmsMm = null;
    }

    public Long getId() {
        return id;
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

    public Instant getUploadTime() {
        return uploadTime;
    }

    public boolean isPendingAnalysis() {
        return status == WorkStatus.ANALYZING;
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
}