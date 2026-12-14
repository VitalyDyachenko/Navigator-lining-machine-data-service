package ru.ccfit.nsu.navigator.dataservice.entity.machine;

import jakarta.persistence.*;

import java.util.Objects;

// Сущность путевой машины с составным ключом по имени и номеру
@Entity
@Table(name = "machine")
@IdClass(MachineId.class)
public class Machine {

    @Id
    @Column(name = "name", nullable = false, length = 24)
    private String name;

    @Id
    @Column(name = "number", nullable = false)
    private Long number;

    @Column(name = "type_id", nullable = false)
    private Short typeId;

    @Column(name = "single_cable_correction", nullable = false)
    private boolean singleCableCorrection;

    protected Machine() {
    }

    public Machine(
            String name,
            long number,
            short typeId,
            boolean singleCableCorrection
    ) {
        this.name = name;
        this.number = number;
        this.typeId = typeId;
        this.singleCableCorrection = singleCableCorrection;
    }

    // Сверка неизменных атрибутов машины с данными нового файла
    public boolean hasSameAttributes(short typeId, boolean singleCableCorrection) {
        return Objects.equals(this.typeId, typeId)
                && this.singleCableCorrection == singleCableCorrection;
    }

    public String getName() {
        return name;
    }

    public Long getNumber() {
        return number;
    }

    public Short getTypeId() {
        return typeId;
    }

    public boolean isSingleCableCorrection() {
        return singleCableCorrection;
    }
}