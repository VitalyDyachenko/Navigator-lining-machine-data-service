package ru.ccfit.nsu.navigator.dataservice.service.upload;

import org.junit.jupiter.api.Test;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.CrmParsingException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.ParserException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.PrmParsingException;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.MachineData;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.PicketPosition;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.SurveyFlags;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.track.TrackData;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.track.TrackPosition;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.CorrectionParser;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmCorrection;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmFragment;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmFragmentHeader;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmHeader;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.CalculationParser;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmCalculation;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmHeader;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.SurveyParser;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvHeader;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WorkValidatorTest {

	private final WorkValidator validator = new WorkValidator();
	private final SurveyParser surveyParser = new SurveyParser();
	private final CalculationParser calculationParser = new CalculationParser();
	private final CorrectionParser correctionParser = new CorrectionParser();

	// Проверка успешной валидации согласованного реального комплекта файлов
	@Test
	void shouldAcceptConsistentRealWorkPackage() throws Exception {
		ParsedWorkFiles work = loadWorkPackage(
				"work2",
				"/srv/srv2.srv",
				"/prm/prm2.prm",
				"/crm/crm2.crm"
		);

		assertDoesNotThrow(() -> validator.validate(work));
	}

	// Проверка отклонения комплекта при расхождении метаданных пути в PRM
	@Test
	void shouldRejectCalculationWithMismatchedTrackMetadata() throws Exception {
		ParsedWorkFiles base = loadWorkPackage(
				"work4",
				"/srv/srv4.srv",
				"/prm/prm4.prm",
				"/crm/crm4.crm"
		);

		PrmHeader h = base.calculation().header();
		TrackData t = h.track();
		TrackData alteredTrack = new TrackData(
				"99",
				t.begin(),
				t.end(),
				t.administrativeCode(),
				t.railway(),
				t.direction(),
				t.mainTrack(),
				t.peregon(),
				t.station1(),
				t.stationPosition1(),
				t.station2(),
				t.stationPosition2()
		);
		PrmHeader badTrackHeader = new PrmHeader(
				h.signature(), h.version(), h.calculationTime(), h.machine(),
				h.extraExit(), h.flags(), h.channelMask(), h.stepSizeMm(), h.stepCount(),
				h.otvodCount(), h.setup(), h.surveyTime(), alteredTrack,
				h.computerName(), h.channels(), h.cdtHeader(), h.paddingBytes()
		);
		PrmCalculation badTrackCalc = new PrmCalculation(
				badTrackHeader, base.calculation().channelData(), base.calculation().cdtData(),
				base.calculation().otvods(), base.calculation().geoCoordinates()
		);

		ParsedWorkFiles invalid = withCalculation(base, badTrackCalc);
		assertThrows(PrmParsingException.class, () -> validator.validate(invalid));
	}

	// Проверка допуска null-времени съёмки в PRM и отклонения несовпадающего времени
	@Test
	void shouldAllowNullTimeSrvInCalculationAndRejectMismatchedTimeSrv() throws Exception {
		ParsedWorkFiles base = loadWorkPackage(
				"work4",
				"/srv/srv4.srv",
				"/prm/prm4.prm",
				"/crm/crm4.crm"
		);

		PrmHeader baseHeader = base.calculation().header();
		PrmCalculation nullTimeCalc = copyCalculationWithSurveyTime(base.calculation(), null);
		assertDoesNotThrow(() -> validator.validate(withCalculation(base, nullTimeCalc)));

		PrmCalculation wrongTimeCalc = copyCalculationWithSurveyTime(
				base.calculation(),
				baseHeader.surveyTime().plusMinutes(1)
		);
		assertThrows(PrmParsingException.class, () -> validator.validate(withCalculation(base, wrongTimeCalc)));
	}

	// Проверка отклонения пустого имени машины в SRV
	@Test
	void shouldRejectBlankMachineNameInSurvey() throws Exception {
		ParsedWorkFiles base = loadWorkPackage(
				"work2",
				"/srv/srv2.srv",
				"/prm/prm2.prm",
				"/crm/crm2.crm"
		);

		SrvHeader h = base.survey().header();
		MachineData m = h.machine();
		MachineData blankNameMachine = new MachineData(
				m.rawType(), m.machineType(), m.singleCableCorrection(),
				"   ", m.number(),
				m.continuousCorrection(), m.profileEnabled(),
				m.planeSatellite(), m.tampingSleepers(),
				m.alignmentArms(), m.levelingArms(), m.trolleyArms(), m.gaugeWidth()
		);
		SrvHeader badHeader = new SrvHeader(
				h.signature(), h.version(), h.surveyTime(), blankNameMachine, h.flags(),
				h.channelMask(), h.stepSizeMm(), h.stepCount(), h.markerCount(), h.rfidCount(),
				h.track(), h.vpi(), h.channels(), h.undocumentedHeaderBytes()
		);
		SrvSurvey badSurvey = new SrvSurvey(
				badHeader,
				base.survey().channelData(),
				base.survey().markers(),
				base.survey().rfids(),
				base.survey().vpiData()
		);

		ParsedWorkFiles invalid = new ParsedWorkFiles(
				base.baseFilename(),
				base.surveyBytes(),
				base.calculationBytes(),
				base.correctionBytes(),
				badSurvey,
				base.calculation(),
				base.correction()
		);

		assertThrows(ParserException.class, () -> validator.validate(invalid));
	}

	// Проверка отклонения расхождений и невалидных ограничений в CRM
	@Test
	void shouldRejectCorrectionMismatchesAndInvalidFieldConstraints() throws Exception {
		ParsedWorkFiles base = loadWorkPackage(
				"work2",
				"/srv/srv2.srv",
				"/prm/prm2.prm",
				"/crm/crm2.crm"
		);
		CrmCorrection baseCorrection = base.correction();
		CrmHeader h = baseCorrection.header();

		// Несовпадение шага расчёта
		CrmHeader badStepSize = new CrmHeader(
				h.signature(), h.version(), h.correctionTime(), h.machine(), h.flags(),
				h.channelMask(), h.stepSizeMm() + 1, h.stepCount(), h.fragmentCount(),
				h.rfidCount(), h.track(), h.paddingBytes()
		);
		assertThrows(CrmParsingException.class, () ->
				validator.validate(withCorrection(base, new CrmCorrection(badStepSize, baseCorrection.fragments()))));

		// Несовпадение числа шагов
		CrmHeader badStepCount = new CrmHeader(
				h.signature(), h.version(), h.correctionTime(), h.machine(), h.flags(),
				h.channelMask(), h.stepSizeMm(), h.stepCount() + 1, h.fragmentCount(),
				h.rfidCount(), h.track(), h.paddingBytes()
		);
		assertThrows(CrmParsingException.class, () ->
				validator.validate(withCorrection(base, new CrmCorrection(badStepCount, baseCorrection.fragments()))));

		// Несовпадение машины во фрагменте
		CrmFragment baseFrag = baseCorrection.fragments().getFirst();
		CrmFragmentHeader fh = baseFrag.header();
		MachineData wrongMachine = new MachineData(
				fh.machine().rawType(), fh.machine().machineType(), fh.machine().singleCableCorrection(),
				fh.machine().name(), fh.machine().number() + 1,
				fh.machine().continuousCorrection(), fh.machine().profileEnabled(),
				fh.machine().planeSatellite(), fh.machine().tampingSleepers(),
				fh.machine().alignmentArms(), fh.machine().levelingArms(),
				fh.machine().trolleyArms(), fh.machine().gaugeWidth()
		);
		CrmFragmentHeader wrongFragHeader = new CrmFragmentHeader(
				wrongMachine, fh.startTime(), fh.endTime(),
				fh.startPicket(), fh.endPicket(),
				fh.startPosStepTenths(), fh.endPosStepTenths(),
				fh.flags(), fh.channelMask(), fh.stepSizeMm(), fh.stepCount(),
				fh.cycleCount(), fh.markerCount(), fh.rfidCount(), fh.controlPointCount(),
				fh.reservedXxxxCount(), fh.reserved0(), fh.blockSize(),
				fh.software(), fh.operatorText(), fh.hasExtendedMetadata(),
				fh.remarkMask(), fh.startElementType(), fh.endElementType(),
				fh.hardwareMnk(), fh.hardwareSystem(), fh.hardwareRfid(), fh.hardwareRfb(),
				fh.stepCalibration(), fh.aoutCalibrations(), fh.ainCalibrations(), fh.reservedTail()
		);
		assertThrows(CrmParsingException.class, () ->
				validator.validate(withCorrection(
						base,
						new CrmCorrection(h, List.of(new CrmFragment(wrongFragHeader, baseFrag.data())))
				)));

		// Запрещённое значение Press = 2
		SurveyFlags badPressFlags = new SurveyFlags(
				h.flags().againstPicketage(), h.flags().movingBackward(), 2,
				h.flags().shortChord(), h.flags().intertrackSpace(),
				h.flags().markerAtFront(), h.flags().dlsEnabled(), h.flags().reservedFlags()
		);
		CrmHeader badPressHeader = new CrmHeader(
				h.signature(), h.version(), h.correctionTime(), h.machine(), badPressFlags,
				h.channelMask(), h.stepSizeMm(), h.stepCount(), h.fragmentCount(),
				h.rfidCount(), h.track(), h.paddingBytes()
		);
		assertThrows(CrmParsingException.class, () ->
				validator.validate(withCorrection(base, new CrmCorrection(badPressHeader, baseCorrection.fragments()))));

		// Выход пикета фрагмента за границы допустимого диапазона
		CrmFragmentHeader badPicketHeader = new CrmFragmentHeader(
				fh.machine(), fh.startTime(), fh.endTime(),
				new PicketPosition(158, 10, 0.0f), fh.endPicket(),
				fh.startPosStepTenths(), fh.endPosStepTenths(),
				fh.flags(), fh.channelMask(), fh.stepSizeMm(), fh.stepCount(),
				fh.cycleCount(), fh.markerCount(), fh.rfidCount(), fh.controlPointCount(),
				fh.reservedXxxxCount(), fh.reserved0(), fh.blockSize(),
				fh.software(), fh.operatorText(), fh.hasExtendedMetadata(),
				fh.remarkMask(), fh.startElementType(), fh.endElementType(),
				fh.hardwareMnk(), fh.hardwareSystem(), fh.hardwareRfid(), fh.hardwareRfb(),
				fh.stepCalibration(), fh.aoutCalibrations(), fh.ainCalibrations(), fh.reservedTail()
		);
		assertThrows(CrmParsingException.class, () ->
				validator.validate(withCorrection(
						base,
						new CrmCorrection(h, List.of(new CrmFragment(badPicketHeader, baseFrag.data())))
				)));
	}

	// Проверка допуска разных границ пикетажа в CRM и отклонения несовпадения метаданных участка
	@Test
	void shouldAllowDifferentPicketBoundsInCorrectionAndRejectMismatchedTrackMetadata() throws Exception {
		ParsedWorkFiles base = loadWorkPackage(
				"work2",
				"/srv/srv2.srv",
				"/prm/prm2.prm",
				"/crm/crm2.crm"
		);
		CrmCorrection baseCorrection = base.correction();
		CrmHeader h = baseCorrection.header();
		TrackData t = h.track();

		TrackData differentBoundsTrack = new TrackData(
				t.trackNumber(),
				new TrackPosition(t.begin().km(), (short) (t.begin().meters() + 10), t.begin().millimeters()),
				t.end(),
				t.administrativeCode(),
				t.railway(),
				t.direction(),
				t.mainTrack(),
				t.peregon(),
				t.station1(),
				t.stationPosition1(),
				t.station2(),
				t.stationPosition2()
		);
		CrmHeader differentBoundsHeader = new CrmHeader(
				h.signature(), h.version(), h.correctionTime(), h.machine(), h.flags(),
				h.channelMask(), h.stepSizeMm(), h.stepCount(), h.fragmentCount(),
				h.rfidCount(), differentBoundsTrack, h.paddingBytes()
		);
		assertDoesNotThrow(() -> validator.validate(withCorrection(
				base,
				new CrmCorrection(differentBoundsHeader, baseCorrection.fragments())
		)));

		TrackData mismatchedMetadataTrack = new TrackData(
				"99",
				t.begin(),
				t.end(),
				t.administrativeCode(),
				t.railway(),
				t.direction(),
				t.mainTrack(),
				t.peregon(),
				t.station1(),
				t.stationPosition1(),
				t.station2(),
				t.stationPosition2()
		);
		CrmHeader mismatchedHeader = new CrmHeader(
				h.signature(), h.version(), h.correctionTime(), h.machine(), h.flags(),
				h.channelMask(), h.stepSizeMm(), h.stepCount(), h.fragmentCount(),
				h.rfidCount(), mismatchedMetadataTrack, h.paddingBytes()
		);
		assertThrows(CrmParsingException.class, () -> validator.validate(withCorrection(
				base,
				new CrmCorrection(mismatchedHeader, baseCorrection.fragments())
		)));
	}

	private ParsedWorkFiles loadWorkPackage(
			String baseFilename,
			String srvPath,
			String prmPath,
			String crmPath
	) throws Exception {
		byte[] srvBytes = loadResource(srvPath);
		byte[] prmBytes = loadResource(prmPath);
		byte[] crmBytes = loadResource(crmPath);
		return new ParsedWorkFiles(
				baseFilename,
				srvBytes,
				prmBytes,
				crmBytes,
				surveyParser.parse(srvBytes),
				calculationParser.parse(prmBytes),
				correctionParser.parse(crmBytes)
		);
	}

	private ParsedWorkFiles withCalculation(ParsedWorkFiles base, PrmCalculation calculation) {
		return new ParsedWorkFiles(
				base.baseFilename(),
				base.surveyBytes(),
				base.calculationBytes(),
				base.correctionBytes(),
				base.survey(),
				calculation,
				base.correction()
		);
	}

	private ParsedWorkFiles withCorrection(ParsedWorkFiles base, CrmCorrection correction) {
		return new ParsedWorkFiles(
				base.baseFilename(),
				base.surveyBytes(),
				base.calculationBytes(),
				base.correctionBytes(),
				base.survey(),
				base.calculation(),
				correction
		);
	}

	private PrmCalculation copyCalculationWithSurveyTime(PrmCalculation calc, LocalDateTime surveyTime) {
		PrmHeader s = calc.header();
		PrmHeader header = new PrmHeader(
				s.signature(),
				s.version(),
				s.calculationTime(),
				s.machine(),
				s.extraExit(),
				s.flags(),
				s.channelMask(),
				s.stepSizeMm(),
				s.stepCount(),
				s.otvodCount(),
				s.setup(),
				surveyTime,
				s.track(),
				s.computerName(),
				s.channels(),
				s.cdtHeader(),
				s.paddingBytes()
		);
		return new PrmCalculation(
				header,
				calc.channelData(),
				calc.cdtData(),
				calc.otvods(),
				calc.geoCoordinates()
		);
	}

	private byte[] loadResource(String path) throws Exception {
		try (InputStream input = getClass().getResourceAsStream(path)) {
			if (input == null) {
				throw new IllegalStateException("Test file not found: " + path);
			}
			return input.readAllBytes();
		}
	}
}