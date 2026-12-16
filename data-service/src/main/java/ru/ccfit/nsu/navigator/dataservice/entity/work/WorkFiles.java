package ru.ccfit.nsu.navigator.dataservice.entity.work;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "work_files")
public class WorkFiles {

    @Id
    private Long id;

    @Column(name = "filename", nullable = false)
    private String filename;

    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "survey_file", nullable = false)
    private byte[] surveyFile;

    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "calculation_file", nullable = false)
    private byte[] calculationFile;

    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "work_file", nullable = false)
    private byte[] workFile;

    protected WorkFiles() {
    }

    public WorkFiles(
            Long id,
            String filename,
            byte[] surveyFile,
            byte[] calculationFile,
            byte[] workFile
    ) {
        this.id = id;
        this.filename = filename;
        this.surveyFile = surveyFile;
        this.calculationFile = calculationFile;
        this.workFile = workFile;
    }

    public Long getId() {
        return id;
    }

    public String getFilename() {
        return filename;
    }

    public byte[] getSurveyFile() {
        return surveyFile;
    }

    public byte[] getCalculationFile() {
        return calculationFile;
    }

    public byte[] getWorkFile() {
        return workFile;
    }
}