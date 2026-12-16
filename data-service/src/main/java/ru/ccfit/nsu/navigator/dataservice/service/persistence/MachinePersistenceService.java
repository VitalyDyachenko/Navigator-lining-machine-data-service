package ru.ccfit.nsu.navigator.dataservice.service.persistence;

import org.springframework.stereotype.Service;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.Machine;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.MachineId;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.MachineParams;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.ParserException;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.MachineData;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineParamsRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineRepository;

@Service
public class MachinePersistenceService {

	private final MachineRepository machineRepository;
	private final MachineParamsRepository machineParamsRepository;

	public MachinePersistenceService(
			MachineRepository machineRepository,
			MachineParamsRepository machineParamsRepository
	) {
		this.machineRepository = machineRepository;
		this.machineParamsRepository = machineParamsRepository;
	}

	// Сохранение новой машины или валидация существующей по паре имени и номера
	public Machine getOrCreateMachine(MachineData source) {
		if (source.name() == null || source.name().isBlank()) {
			throw new ParserException("Machine name must not be blank");
		}
		if (source.machineType() < 0 || source.machineType() > 3) {
			throw new ParserException("Unsupported machine type: " + source.machineType());
		}

		short typeId = (short) source.machineType();

		machineRepository.insertIfMissing(
				source.name(),
				source.number(),
				typeId,
				source.singleCableCorrection()
		);

		Machine machine = machineRepository.findById(new MachineId(source.name(), source.number()))
				.orElseThrow(() -> new IllegalStateException(
						"Machine not found after insertIfMissing"
				));

		if (!machine.hasSameAttributes(typeId, source.singleCableCorrection())) {
			throw new ParserException(
					"Machine attributes mismatch for name='" + source.name()
							+ "', number=" + source.number()
							+ ": existing={type=" + machine.getTypeId()
							+ ", singleCable=" + machine.isSingleCableCorrection()
							+ "}, incoming={type=" + typeId
							+ ", singleCable=" + source.singleCableCorrection() + "}"
			);
		}

		return machine;
	}

	public MachineParams getOrCreateMachineParams(Machine machine, MachineData source) {
		MachineParams params = new MachineParams(
				machine,
				source.continuousCorrection(),
				source.profileEnabled(),
				source.planeSatellite(),
				source.tampingSleepers(),
				source.alignmentArms(),
				source.levelingArms(),
				source.trolleyArms(),
				source.gaugeWidth()
		);

		return machineParamsRepository.findAllByMachine_NameAndMachine_Number(
						machine.getName(),
						machine.getNumber()
				)
				.stream()
				.filter(existing -> existing.hasSameSettings(params))
				.findFirst()
				.orElseGet(() -> machineParamsRepository.save(params));
	}
}