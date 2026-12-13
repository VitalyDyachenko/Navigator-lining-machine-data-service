package ru.ccfit.nsu.navigator.dataservice.service.persistence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.Machine;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.MachineId;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.MachineParams;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.ParserException;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.MachineData;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineParamsRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MachinePersistenceServiceTest {

	@Mock
	private MachineRepository machineRepository;

	@Mock
	private MachineParamsRepository machineParamsRepository;

	private MachinePersistenceService service;

	@BeforeEach
	void setUp() {
		service = new MachinePersistenceService(machineRepository, machineParamsRepository);
	}

	// Проверка сохранения и повторного использования машины при совпадении атрибутов
	@Test
	void getOrCreateMachine_whenValidAndMatching_shouldReturnMachine() {
		MachineData source = createMachineData("Duomatic 09-32 CSM K", 74L, 2, false);
		Machine stored = new Machine("Duomatic 09-32 CSM K", 74L, (short) 2, false);
		when(machineRepository.findById(new MachineId("Duomatic 09-32 CSM K", 74L)))
				.thenReturn(Optional.of(stored));

		Machine result = service.getOrCreateMachine(source);

		assertSame(stored, result);
		verify(machineRepository).insertIfMissing("Duomatic 09-32 CSM K", 74L, (short) 2, false);
	}

	// Проверка отклонения пустого имени машины до обращения к БД
	@Test
	void getOrCreateMachine_whenNameBlank_shouldThrowParserException() {
		MachineData blankName = createMachineData("   ", 74L, 2, false);

		assertThrows(ParserException.class, () -> service.getOrCreateMachine(blankName));
		verifyNoInteractions(machineRepository);
	}

	// Проверка отклонения загрузки при несовпадении typeId или singleCableCorrection у существующей машины
	@Test
	void getOrCreateMachine_whenAttributesConflict_shouldThrowParserException() {
		MachineData conflictingType = createMachineData("Duomatic 09-32 CSM K", 74L, 1, false);
		Machine stored = new Machine("Duomatic 09-32 CSM K", 74L, (short) 2, false);
		when(machineRepository.findById(new MachineId("Duomatic 09-32 CSM K", 74L)))
				.thenReturn(Optional.of(stored));

		assertThrows(ParserException.class, () -> service.getOrCreateMachine(conflictingType));

		MachineData conflictingCable = createMachineData("Duomatic 09-32 CSM K", 74L, 2, true);
		assertThrows(ParserException.class, () -> service.getOrCreateMachine(conflictingCable));
	}

	// Проверка выборки параметров машины по составному ключу имени и номера
	@Test
	void getOrCreateMachineParams_shouldQueryByNameAndNumber() {
		Machine machine = new Machine("КВЛ-П", 110L, (short) 0, false);
		MachineData source = createMachineData("КВЛ-П", 110L, 0, false);
		MachineParams existing = new MachineParams(
				machine,
				false,
				false,
				false,
				0,
				source.alignmentArms(),
				source.levelingArms(),
				source.trolleyArms(),
				source.gaugeWidth()
		);
		when(machineParamsRepository.findAllByMachine_NameAndMachine_Number("КВЛ-П", 110L))
				.thenReturn(List.of(existing));

		MachineParams result = service.getOrCreateMachineParams(machine, source);

		assertEquals(existing, result);
		verify(machineParamsRepository, never()).save(any());
	}

	private MachineData createMachineData(
			String name,
			long number,
			int machineType,
			boolean singleCableCorrection
	) {
		return new MachineData(
				0,
				machineType,
				singleCableCorrection,
				name,
				number,
				false,
				false,
				false,
				0,
				new int[]{0, 9855, 4715, 6015, 0},
				new int[]{0, 9820, 3985, 0, 0},
				new int[]{890, 1515, 1560, 210},
				1520
		);
	}
}