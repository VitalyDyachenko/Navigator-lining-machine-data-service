package ru.ccfit.nsu.navigator.dataservice.service.persistence;

import org.springframework.stereotype.Service;
import ru.ccfit.nsu.navigator.dataservice.entity.correction.*;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.Machine;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.MachineParams;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.PicketPosition;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.SurveyFlags;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.marker.MarkerData;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.track.TrackData;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.*;
import ru.ccfit.nsu.navigator.dataservice.repository.correction.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class CorrectionPersistenceService {

	private static final int CALIBRATION_CHANNEL_COUNT = 8;

	private final CorrectionRepository correctionRepository;
	private final CorrectionFragmentRepository fragmentRepository;
	private final CorrectionFragmentHardwareRepository hardwareRepository;
	private final CorrectionFragmentChannelRepository channelRepository;
	private final CorrectionPruCycleRepository pruCycleRepository;
	private final CorrectionMarkerRepository markerRepository;
	private final CorrectionRfidRepository rfidRepository;
	private final CorrectionControlPointRepository controlPointRepository;
	private final MachinePersistenceService machinePersistenceService;

	public CorrectionPersistenceService(
			CorrectionRepository correctionRepository,
			CorrectionFragmentRepository fragmentRepository,
			CorrectionFragmentHardwareRepository hardwareRepository,
			CorrectionFragmentChannelRepository channelRepository,
			CorrectionPruCycleRepository pruCycleRepository,
			CorrectionMarkerRepository markerRepository,
			CorrectionRfidRepository rfidRepository,
			CorrectionControlPointRepository controlPointRepository,
			MachinePersistenceService machinePersistenceService
	) {
		this.correctionRepository = correctionRepository;
		this.fragmentRepository = fragmentRepository;
		this.hardwareRepository = hardwareRepository;
		this.channelRepository = channelRepository;
		this.pruCycleRepository = pruCycleRepository;
		this.markerRepository = markerRepository;
		this.rfidRepository = rfidRepository;
		this.controlPointRepository = controlPointRepository;
		this.machinePersistenceService = machinePersistenceService;
	}

	// Сохранение истории выправки в БД по идентификатору работы
	public void save(Long workId, CrmCorrection correction) {
		saveCorrection(workId, correction.header());

		List<CrmFragment> fragments = correction.fragments();
		for (int i = 0; i < fragments.size(); i++) {
			saveFragment(workId, i, fragments.get(i));
		}
	}

	private void saveCorrection(Long workId, CrmHeader header) {
		SurveyFlags flags = header.flags();
		TrackData track = header.track();
		Correction entity = new Correction(
				workId,
				(short) header.version(),
				header.correctionTime(),
				header.channelMask()
		);

		entity.setTrackRange(
				track.begin().km(), track.begin().meters(), track.begin().millimeters(),
				track.end().km(), track.end().meters(), track.end().millimeters()
		);

		entity.setFlags(
				flags.againstPicketage(),
				flags.movingBackward(),
				flags.press() == 0 || flags.press() == 3,
				flags.press() == 1 || flags.press() == 3,
				flags.shortChord(),
				(short) flags.intertrackSpace(),
				flags.markerAtFront(),
				flags.dlsEnabled()
		);

		correctionRepository.saveAndFlush(entity);
	}

	private void saveFragment(Long workId, int fragmentIndex, CrmFragment source) {
		CrmFragmentHeader header = source.header();
		CrmFragmentData data = source.data();

		Machine machine = machinePersistenceService.getOrCreateMachine(header.machine());
		MachineParams params = machinePersistenceService.getOrCreateMachineParams(machine, header.machine());

		PicketPosition startPicket = header.startPicket();
		PicketPosition endPicket = header.endPicket();

		CorrectionFragment fragment = new CorrectionFragment(
				workId,
				(short) fragmentIndex,
				params,
				header.startTime(),
				header.endTime(),
				(short) startPicket.kilometer(),
				(short) startPicket.picket(),
				startPicket.meter(),
				(short) endPicket.kilometer(),
				(short) endPicket.picket(),
				endPicket.meter(),
				header.startPosStepTenths(),
				header.endPosStepTenths(),
				header.channelMask(),
				header.stepSizeMm(),
				header.stepCount()
		);

		CrmFragmentFlags flags = header.flags();
		fragment.setFlags(
				flags.againstPicketage(),
				flags.movingBackward(),
				flags.press() == 0 || flags.press() == 3,
				flags.press() == 1 || flags.press() == 3,
				flags.shortChord(),
				(short) flags.intertrackSpace(),
				flags.markerAtFront(),
				flags.dlsEnabled(),
				flags.setupMark(),
				flags.navigatorVpi()
		);

		CrmSoftwareVersion sw = header.software();
		fragment.setMetadata(
				sw.type(),
				(short) sw.major(),
				(short) sw.minor(),
				(short) sw.build(),
				(short) sw.revision(),
				header.operatorText(),
				header.remarkMask(),
				(short) header.startElementType(),
				(short) header.endElementType()
		);

		CorrectionFragment saved = fragmentRepository.save(fragment);
		Long fragmentId = saved.getId();

		if (header.hasExtendedMetadata()) {
			saveHardware(fragmentId, header);
		}
		saveChannels(fragmentId, data.channelData());
		saveCycles(fragmentId, data.cycles());
		saveMarkers(fragmentId, data.markers());
		saveRfids(fragmentId, data.rfids());
		saveControlPoints(fragmentId, data.controlPoints());
	}

	private void saveHardware(Long fragmentId, CrmFragmentHeader header) {
		CrmHardwareInfo mnk = header.hardwareMnk();
		CrmHardwareInfo system = header.hardwareSystem();
		CrmHardwareInfo rfid = header.hardwareRfid();
		CrmHardwareInfo rfb = header.hardwareRfb();
		CrmChannelCalibration step = header.stepCalibration();

		CorrectionFragmentHardware entity = new CorrectionFragmentHardware(
				fragmentId,
				(short) mnk.major(),
				(short) mnk.minor(),
				mnk.description(),
				(short) system.major(),
				(short) system.minor(),
				system.description(),
				(short) rfid.major(),
				(short) rfid.minor(),
				rfid.description(),
				(short) rfb.major(),
				(short) rfb.minor(),
				rfb.description(),
				step.msErrorTenth(),
				step.calibrationDate(),
				extractErrors(header.aoutCalibrations()),
				extractDates(header.aoutCalibrations()),
				extractErrors(header.ainCalibrations()),
				extractDates(header.ainCalibrations())
		);

		hardwareRepository.save(entity);
	}

	private short[] extractErrors(List<CrmChannelCalibration> calibrations) {
		short[] errors = new short[CALIBRATION_CHANNEL_COUNT];
		for (int i = 0; i < CALIBRATION_CHANNEL_COUNT; i++) {
			errors[i] = calibrations.get(i).msErrorTenth();
		}
		return errors;
	}

	private LocalDate[] extractDates(List<CrmChannelCalibration> calibrations) {
		LocalDate[] dates = new LocalDate[CALIBRATION_CHANNEL_COUNT];
		for (int i = 0; i < CALIBRATION_CHANNEL_COUNT; i++) {
			dates[i] = calibrations.get(i).calibrationDate();
		}
		return dates;
	}

	private void saveChannels(Long fragmentId, Map<Integer, byte[]> source) {
		if (source.isEmpty()) {
			return;
		}

		List<CorrectionFragmentChannel> channels = new ArrayList<>(source.size());
		for (Map.Entry<Integer, byte[]> entry : source.entrySet()) {
			channels.add(new CorrectionFragmentChannel(
					fragmentId,
					entry.getKey().shortValue(),
					entry.getValue()
			));
		}

		channelRepository.saveAll(channels);
	}

	private void saveCycles(Long fragmentId, List<CrmPruCycle> source) {
		if (source.isEmpty()) {
			return;
		}

		List<CorrectionPruCycle> cycles = new ArrayList<>(source.size());
		for (CrmPruCycle item : source) {
			cycles.add(new CorrectionPruCycle(
					fragmentId,
					item.posStepTenths(),
					item.recordedTime(),
					(short) item.cycleDurationTenthSec(),
					(short) item.cycleNumber(),
					item.rightPress(),
					item.alignmentEnabled(),
					item.leftLiftEnabled(),
					item.rightLiftEnabled(),
					item.deltaAlignment(),
					item.deltaLeftLift(),
					item.deltaRightLift(),
					item.alertRegim(),
					item.alertSkipTrack(),
					item.alertRollback()
			));
		}

		pruCycleRepository.saveAll(cycles);
	}

	private void saveMarkers(Long fragmentId, List<MarkerData> source) {
		if (source.isEmpty()) {
			return;
		}

		List<CorrectionMarker> markers = new ArrayList<>(source.size());
		for (MarkerData item : source) {
			markers.add(new CorrectionMarker(fragmentId, (short) item.type(), item.stepIndex()));
		}

		markerRepository.saveAll(markers);
	}

	private void saveRfids(Long fragmentId, List<CrmRfid> source) {
		if (source.isEmpty()) {
			return;
		}

		List<CorrectionRfid> rfids = new ArrayList<>(source.size());
		for (CrmRfid item : source) {
			rfids.add(new CorrectionRfid(
					fragmentId,
					item.timestampMs(),
					item.syncPulseCount(),
					item.tagIdentifier(),
					item.dataBlock(),
					item.odometerDeltaLenM(),
					item.odometerScaleAdj(),
					(short) item.blockMask(),
					(short) item.pointCount(),
					item.hasError(),
					item.controlDistanceM()
			));
		}

		rfidRepository.saveAll(rfids);
	}

	private void saveControlPoints(Long fragmentId, List<CrmControlPoint> source) {
		if (source.isEmpty()) {
			return;
		}

		List<CorrectionControlPoint> points = new ArrayList<>(source.size());
		for (CrmControlPoint item : source) {
			points.add(new CorrectionControlPoint(
					fragmentId,
					(short) item.regimCode(),
					(short) item.tempCtrl(),
					item.recordedTime(),
					item.interfaceRegulators(),
					item.externalRegulators(),
					item.leftRailTempC(),
					item.rightRailTempC(),
					item.airTempC()
			));
		}

		controlPointRepository.saveAll(points);
	}
}