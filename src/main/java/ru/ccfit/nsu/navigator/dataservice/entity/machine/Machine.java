package ru.ccfit.nsu.navigator.dataservice.entity.machine;

import jakarta.persistence.*;

@Entity
@Table(name = "machine")
public class Machine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "number")
    private Long number;

    @Column(name = "name")
    private String name;

    @Column(name = "type_id")
    private Short typeId;

    @Column(name = "single_cable_correction", nullable = false)
    private boolean singleCableCorrection;

    protected Machine() {
    }

    public Machine(
            long number,
            String name,
            short typeId,
            boolean singleCableCorrection
    ) {
        this.number = number;
        this.name = name;
        this.typeId = typeId;
        this.singleCableCorrection = singleCableCorrection;
    }

    public Long getId() {
        return id;
    }
}