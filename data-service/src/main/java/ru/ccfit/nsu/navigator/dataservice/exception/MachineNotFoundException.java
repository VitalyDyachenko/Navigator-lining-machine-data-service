package ru.ccfit.nsu.navigator.dataservice.exception;

import org.springframework.http.HttpStatus;

// Исключение при отсутствии машины с указанными именем и номером
public class MachineNotFoundException extends AppException {

	public MachineNotFoundException(String name, Long number) {
		super(
				HttpStatus.NOT_FOUND,
				"MACHINE_NOT_FOUND",
				"Machine with name '" + name + "' and number " + number + " not found"
		);
	}
}