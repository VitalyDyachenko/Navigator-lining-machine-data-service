package ru.ccfit.nsu.navigator.dataservice.entity.machine;

import java.io.Serializable;
import java.util.Objects;

// Составной первичный ключ сущности машины
public class MachineId implements Serializable {

	private String name;
	private Long number;

	public MachineId() {
	}

	public MachineId(String name, Long number) {
		this.name = name;
		this.number = number;
	}

	public String getName() {
		return name;
	}

	public Long getNumber() {
		return number;
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj) {
			return true;
		}
		if (!(obj instanceof MachineId other)) {
			return false;
		}

		return Objects.equals(name, other.name)
				&& Objects.equals(number, other.number);
	}

	@Override
	public int hashCode() {
		return Objects.hash(name, number);
	}
}