package ru.ccfit.nsu.navigator.dataservice.service.upload;

import org.springframework.stereotype.Service;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.CrmParsingException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.ParserException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.PrmParsingException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.SrvParsingException;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.ChannelInfo;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.MachineData;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.PicketPosition;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.SurveyFlags;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.marker.MarkerData;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.track.StationPositionData;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.track.TrackData;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmChannelCalibration;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmControlPoint;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmCorrection;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmFragment;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmFragmentData;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmFragmentFlags;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmFragmentHeader;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmHeader;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmPruCycle;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmRfid;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.PrmChannelDataParser;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmCalculation;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmExtraExit;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmHeader;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmOtvod;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvHeader;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvVpiData;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.vpiD.SrvSwitch;

import java.util.List;
import java.util.Objects;

// Семантическая и кросс-файловая валидация разобранных данных работы до открытия транзакции БД
@Service
public class WorkValidator {

	private static final int MAX_CHANNEL_INDEX = 15;
	private static final int MAX_PHYSICAL_TYPE_ID = 5;
	private static final int MAX_OTVOD_MODE_ID = 4;
	private static final int MAX_OTVOD_SOURCE_ID = 3;
	private static final int MAX_CHANNEL_MASK = 65535;
	private static final int MAX_REMARK_MASK = 65535;
	private static final int MAX_INTERTRACK_SPACE = 3;
	private static final int MAX_MARKER_TYPE_ID = 17;
	private static final int MAX_CYCLE_DURATION_TENTH_SEC = 127;
	private static final int MAX_CYCLE_NUMBER = 3;
	private static final int MAX_RFID_BLOCK_MASK = 15;
	private static final int MAX_RFID_POINT_COUNT = 2047;
	private static final int MAX_CTRL_REGIM_CODE = 8191;
	private static final int MAX_CTRL_TEMP_CTRL = 3;
	private static final int CALIBRATION_CHANNEL_COUNT = 8;
	private static final int INTERFACE_REGULATOR_COUNT = 8;
	private static final int EXTERNAL_REGULATOR_COUNT = 5;

	private final PrmChannelDataParser prmChannelDataParser = new PrmChannelDataParser();

	// Полная проверка корректности SRV, PRM, CRM и согласованности их общих метаданных
	public void validate(ParsedWorkFiles work) {
		SrvSurvey survey = work.survey();
		validateSurvey(survey);
		validateCalculation(survey, work.calculation());
		validateCorrection(survey, work.correction());
	}

	private void validateSurvey(SrvSurvey survey) {
		SrvHeader header = survey.header();
		validateMachineAttributes(header.machine());
		validateTrackReferences(header.track());

		if (header.surveyTime() == null) {
			throw new SrvParsingException("Missing SRV surveyTime");
		}

		int press = header.flags().press();
		if (press == 2 || press < 0 || press > 3) {
			throw new SrvParsingException("Unsupported press value: " + press);
		}

		ChannelInfo[] channels = header.channels();
		for (Integer index : survey.channelData().keySet()) {
			if (index < 0 || index >= channels.length || index > MAX_CHANNEL_INDEX) {
				throw new SrvParsingException("Invalid channel index: " + index);
			}
		}

		validateSurveyVpi(survey.vpiData());
	}

	private void validateSurveyVpi(SrvVpiData vpi) {
		if (vpi.fragment() != null) {
			int direction = vpi.fragment().picketDirection();
			if (direction != 0 && direction != 1) {
				throw new SrvParsingException("Invalid fragment direction: " + direction);
			}
		}

		for (SrvSwitch item : vpi.switches()) {
			int direction = item.direction();
			if (direction != 0 && direction != 1 && direction != 2) {
				throw new SrvParsingException("Invalid switch direction: " + direction);
			}
		}
	}

	private void validateCalculation(SrvSurvey survey, PrmCalculation calculation) {
		validateCalculationConsistency(survey, calculation);

		PrmHeader header = calculation.header();
		validateMachineAttributes(header.machine());

		if (header.calculationTime() == null) {
			throw new PrmParsingException("Missing PRM calculationTime");
		}

		validatePrmPress(header.flags().press(), "header");

		PrmExtraExit extraExit = header.extraExit();
		validatePrmPress(extraExit.press(), "extraExit");
		if (extraExit.status() < 0 || extraExit.status() > 3) {
			throw new PrmParsingException("Unsupported ExtraEXIT status: " + extraExit.status());
		}

		ChannelInfo[] info = header.channels();
		for (Integer index : calculation.channelData().keySet()) {
			if (index < 0 || index >= info.length || index > MAX_CHANNEL_INDEX) {
				throw new PrmParsingException("Invalid channel index: " + index);
			}

			ChannelInfo normalized = prmChannelDataParser.resolveEffectiveInfo(info[index]);
			if (normalized.physicalType() < 0 || normalized.physicalType() > MAX_PHYSICAL_TYPE_ID) {
				throw new PrmParsingException(
						"Unsupported channel physical type: " + normalized.physicalType()
				);
			}
		}

		List<PrmOtvod> otvods = calculation.otvods();
		for (int i = 0; i < otvods.size(); i++) {
			PrmOtvod item = otvods.get(i);
			if (item.creationTime() == null) {
				throw new PrmParsingException("Missing PRM otvod[" + i + "] creationTime");
			}
			if (item.mode() < 0 || item.mode() > MAX_OTVOD_MODE_ID) {
				throw new PrmParsingException("Unsupported otvod mode: " + item.mode());
			}
			if (item.source() < 0 || item.source() > MAX_OTVOD_SOURCE_ID) {
				throw new PrmParsingException("Unsupported otvod source: " + item.source());
			}
		}
	}

	private void validateCorrection(SrvSurvey survey, CrmCorrection correction) {
		validateCorrectionConsistency(survey, correction);

		CrmHeader header = correction.header();
		validateMachineAttributes(header.machine());

		if (header.correctionTime() == null) {
			throw new CrmParsingException("Missing CRM correctionTime");
		}

		validateCrmChannelMask(header.channelMask(), "header");
		SurveyFlags flags = header.flags();
		validateCrmPress(flags.press(), "header");
		validateCrmIntertrackSpace(flags.intertrackSpace(), "header");

		List<CrmFragment> fragments = correction.fragments();
		for (int i = 0; i < fragments.size(); i++) {
			validateCrmFragment(i, fragments.get(i));
		}
	}

	private void validateCrmFragment(int fragmentIndex, CrmFragment fragment) {
		CrmFragmentHeader header = fragment.header();
		validateMachineAttributes(header.machine());
		validateCrmFragmentHeader(fragmentIndex, header);

		if (header.hasExtendedMetadata()) {
			validateCalibrationCount(header.aoutCalibrations(), "AOUT");
			validateCalibrationCount(header.ainCalibrations(), "AIN");
		}

		CrmFragmentData data = fragment.data();
		for (Integer index : data.channelData().keySet()) {
			if (index < 0 || index > MAX_CHANNEL_INDEX) {
				throw new CrmParsingException("Invalid fragment channel index: " + index);
			}
		}

		for (CrmPruCycle item : data.cycles()) {
			if (item.cycleDurationTenthSec() < 0 || item.cycleDurationTenthSec() > MAX_CYCLE_DURATION_TENTH_SEC) {
				throw new CrmParsingException("Unsupported PRU cycle duration: " + item.cycleDurationTenthSec());
			}
			if (item.cycleNumber() < 0 || item.cycleNumber() > MAX_CYCLE_NUMBER) {
				throw new CrmParsingException("Unsupported PRU cycle number: " + item.cycleNumber());
			}
		}

		for (MarkerData item : data.markers()) {
			if (item.type() < 0 || item.type() > MAX_MARKER_TYPE_ID) {
				throw new CrmParsingException("Unsupported marker type: " + item.type());
			}
		}

		for (CrmRfid item : data.rfids()) {
			if (item.blockMask() < 0 || item.blockMask() > MAX_RFID_BLOCK_MASK) {
				throw new CrmParsingException("Unsupported RFID block mask: " + item.blockMask());
			}
			if (item.pointCount() < 0 || item.pointCount() > MAX_RFID_POINT_COUNT) {
				throw new CrmParsingException("Unsupported RFID point count: " + item.pointCount());
			}
		}

		for (CrmControlPoint item : data.controlPoints()) {
			if (item.regimCode() < 0 || item.regimCode() > MAX_CTRL_REGIM_CODE) {
				throw new CrmParsingException("Unsupported control point regim code: " + item.regimCode());
			}
			if (item.tempCtrl() < 0 || item.tempCtrl() > MAX_CTRL_TEMP_CTRL) {
				throw new CrmParsingException("Unsupported control point tempCtrl: " + item.tempCtrl());
			}
			if (item.interfaceRegulators().length != INTERFACE_REGULATOR_COUNT
					|| item.externalRegulators().length != EXTERNAL_REGULATOR_COUNT) {
				throw new CrmParsingException(
						"Invalid control point regulator array size: interfaceRegulators="
								+ item.interfaceRegulators().length
								+ " (expected " + INTERFACE_REGULATOR_COUNT + "), externalRegulators="
								+ item.externalRegulators().length
								+ " (expected " + EXTERNAL_REGULATOR_COUNT + ")"
				);
			}
		}
	}

	private void validateMachineAttributes(MachineData source) {
		if (source.name() == null || source.name().isBlank()) {
			throw new ParserException("Machine name must not be blank");
		}
		if (source.machineType() < 0 || source.machineType() > 3) {
			throw new ParserException("Unsupported machine type: " + source.machineType());
		}
	}

	private void validateTrackReferences(TrackData track) {
		int directionId = track.direction().sourceId();

		if (track.mainTrack().directionSourceId() != 0
				&& track.mainTrack().directionSourceId() != directionId) {
			throw new SrvParsingException(
					"Inconsistent railway references in SRV: mainTrack.directionSourceId="
							+ track.mainTrack().directionSourceId()
							+ " does not match direction.sourceId=" + directionId
			);
		}

		if (track.peregon().directionSourceId() != directionId) {
			throw new SrvParsingException(
					"Inconsistent railway references in SRV: peregon.directionSourceId="
							+ track.peregon().directionSourceId()
							+ " does not match direction.sourceId=" + directionId
			);
		}

		if (track.peregon().startStationSourceId() != track.station1().sourceId()) {
			throw new SrvParsingException(
					"Inconsistent railway references in SRV: peregon.startStationSourceId="
							+ track.peregon().startStationSourceId()
							+ " does not match station1.sourceId=" + track.station1().sourceId()
			);
		}

		if (track.peregon().endStationSourceId() != track.station2().sourceId()) {
			throw new SrvParsingException(
					"Inconsistent railway references in SRV: peregon.endStationSourceId="
							+ track.peregon().endStationSourceId()
							+ " does not match station2.sourceId=" + track.station2().sourceId()
			);
		}

		validateStationPositionReferences(
				track.stationPosition1(),
				track.station1().sourceId(),
				track.mainTrack().sourceId(),
				"STANKM1"
		);

		validateStationPositionReferences(
				track.stationPosition2(),
				track.station2().sourceId(),
				track.mainTrack().sourceId(),
				"STANKM2"
		);
	}

	private void validateStationPositionReferences(
			StationPositionData position,
			int expectedStationSourceId,
			int expectedMainTrackSourceId,
			String positionName
	) {
		if (position.stationSourceId() != expectedStationSourceId) {
			throw new SrvParsingException(
					positionName + ": station source ID mismatch (actual="
							+ position.stationSourceId()
							+ ", expected=" + expectedStationSourceId + ")"
			);
		}

		if (position.mainTrackSourceId() != expectedMainTrackSourceId) {
			throw new SrvParsingException(
					positionName + ": main track source ID mismatch (actual="
							+ position.mainTrackSourceId()
							+ ", expected=" + expectedMainTrackSourceId + ")"
			);
		}
	}

	private void validateCalculationConsistency(SrvSurvey survey, PrmCalculation calculation) {
		SrvHeader srv = survey.header();
		PrmHeader prm = calculation.header();

		if (prm.stepSizeMm() != srv.stepSizeMm()) {
			throw new PrmParsingException(
					"Step size mismatch with SRV: PRM=" + prm.stepSizeMm()
							+ ", SRV=" + srv.stepSizeMm()
			);
		}

		if (prm.stepCount() != srv.stepCount()) {
			throw new PrmParsingException(
					"Step count mismatch with SRV: PRM=" + prm.stepCount()
							+ ", SRV=" + srv.stepCount()
			);
		}

		if (prm.surveyTime() != null && !prm.surveyTime().equals(srv.surveyTime())) {
			throw new PrmParsingException(
					"Survey time mismatch with SRV: PRM=" + prm.surveyTime()
							+ ", SRV=" + srv.surveyTime()
			);
		}

		if (!hasSameMachineIdentity(srv.machine(), prm.machine())) {
			throw new PrmParsingException(
					"Machine identity mismatch with SRV: PRM=" + formatMachineIdentity(prm.machine())
							+ ", SRV=" + formatMachineIdentity(srv.machine())
			);
		}

		srv.track().findMetadataMismatch(prm.track()).ifPresent(mismatch -> {
			throw new PrmParsingException("Track metadata mismatch with SRV: " + mismatch);
		});
	}

	private void validateCorrectionConsistency(SrvSurvey survey, CrmCorrection correction) {
		SrvHeader srv = survey.header();
		CrmHeader crm = correction.header();

		if (crm.stepSizeMm() != srv.stepSizeMm()) {
			throw new CrmParsingException(
					"Step size mismatch with SRV: CRM=" + crm.stepSizeMm()
							+ ", SRV=" + srv.stepSizeMm()
			);
		}

		if (crm.stepCount() != srv.stepCount()) {
			throw new CrmParsingException(
					"Step count mismatch with SRV: CRM=" + crm.stepCount()
							+ ", SRV=" + srv.stepCount()
			);
		}

		srv.track().findMetadataMismatch(crm.track()).ifPresent(mismatch -> {
			throw new CrmParsingException("Track metadata mismatch with SRV: " + mismatch);
		});

		validateCrmMachineIdentity(srv.machine(), crm.machine(), "header");

		List<CrmFragment> fragments = correction.fragments();
		for (int i = 0; i < fragments.size(); i++) {
			validateCrmMachineIdentity(
					srv.machine(),
					fragments.get(i).header().machine(),
					"fragment " + i
			);
		}
	}

	private void validateCrmMachineIdentity(MachineData srvMachine, MachineData crmMachine, String source) {
		if (!hasSameMachineIdentity(srvMachine, crmMachine)) {
			throw new CrmParsingException(
					"Machine identity mismatch with SRV in " + source
							+ ": CRM=" + formatMachineIdentity(crmMachine)
							+ ", SRV=" + formatMachineIdentity(srvMachine)
			);
		}
	}

	private boolean hasSameMachineIdentity(MachineData first, MachineData second) {
		return first.machineType() == second.machineType()
				&& first.singleCableCorrection() == second.singleCableCorrection()
				&& first.number() == second.number()
				&& Objects.equals(first.name(), second.name());
	}

	private String formatMachineIdentity(MachineData machine) {
		return "{type=" + machine.machineType()
				+ ", singleCable=" + machine.singleCableCorrection()
				+ ", number=" + machine.number()
				+ ", name='" + machine.name() + "'}";
	}

	private void validatePrmPress(int press, String source) {
		if (press == 2 || press < 0 || press > 3) {
			throw new PrmParsingException("Unsupported " + source + " press value: " + press);
		}
	}

	private void validateCrmFragmentHeader(int fragmentIndex, CrmFragmentHeader header) {
		String fragmentPrefix = "fragment " + fragmentIndex;

		if (header.startTime() == null) {
			throw new CrmParsingException("Missing startTime in " + fragmentPrefix);
		}
		if (header.endTime() == null) {
			throw new CrmParsingException("Missing endTime in " + fragmentPrefix);
		}
		if (header.startTime().isAfter(header.endTime())) {
			throw new CrmParsingException(
					"Fragment startTime must not be after endTime in " + fragmentPrefix
							+ ": " + header.startTime() + " > " + header.endTime()
			);
		}

		validatePicket(header.startPicket(), fragmentPrefix + " start");
		validatePicket(header.endPicket(), fragmentPrefix + " end");

		if (header.startPosStepTenths() > header.endPosStepTenths()) {
			throw new CrmParsingException(
					"Invalid IdPOS order in " + fragmentPrefix
							+ ": startPosStepTenths=" + header.startPosStepTenths()
							+ ", endPosStepTenths=" + header.endPosStepTenths()
			);
		}

		CrmFragmentFlags flags = header.flags();
		validateCrmPress(flags.press(), fragmentPrefix);
		validateCrmIntertrackSpace(flags.intertrackSpace(), fragmentPrefix);
		validateCrmChannelMask(header.channelMask(), fragmentPrefix);

		if (header.remarkMask() < 0 || header.remarkMask() > MAX_REMARK_MASK) {
			throw new CrmParsingException(
					"Unsupported remark mask in " + fragmentPrefix + ": " + header.remarkMask()
			);
		}

		validateTrackElementType(header.startElementType(), fragmentPrefix + " start");
		validateTrackElementType(header.endElementType(), fragmentPrefix + " end");
	}

	private void validatePicket(PicketPosition position, String boundary) {
		if (position.kilometer() < Short.MIN_VALUE || position.kilometer() > Short.MAX_VALUE) {
			throw new CrmParsingException("Unsupported " + boundary + " kilometer: " + position.kilometer());
		}
		if (position.picket() < 0 || position.picket() > 9) {
			throw new CrmParsingException("Unsupported " + boundary + " picket: " + position.picket());
		}
	}

	private void validateTrackElementType(int elementType, String boundary) {
		if (elementType != 0 && elementType != 1 && elementType != 2 && elementType != 4) {
			throw new CrmParsingException("Unsupported " + boundary + " track element type: " + elementType);
		}
	}

	private void validateCrmChannelMask(int channelMask, String source) {
		if (channelMask < 0 || channelMask > MAX_CHANNEL_MASK) {
			throw new CrmParsingException("Unsupported " + source + " channel mask: " + channelMask);
		}
	}

	private void validateCrmPress(int press, String source) {
		if (press == 2 || press < 0 || press > 3) {
			throw new CrmParsingException("Unsupported " + source + " press value: " + press);
		}
	}

	private void validateCrmIntertrackSpace(int intertrackSpace, String source) {
		if (intertrackSpace < 0 || intertrackSpace > MAX_INTERTRACK_SPACE) {
			throw new CrmParsingException("Unsupported " + source + " intertrack space: " + intertrackSpace);
		}
	}

	private void validateCalibrationCount(List<CrmChannelCalibration> calibrations, String name) {
		if (calibrations.size() != CALIBRATION_CHANNEL_COUNT) {
			throw new CrmParsingException("Invalid " + name + " calibration count: " + calibrations.size());
		}
	}
}