package ru.ccfit.nsu.navigator.dataservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import ru.ccfit.nsu.navigator.dataservice.dto.DownloadFileResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkFiles;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFileTypeException;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidWorkFilesException;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.CrmParsingException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.PrmParsingException;
import ru.ccfit.nsu.navigator.dataservice.messaging.WorkAnalysisRequestedEvent;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmCorrection;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmCalculation;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkFilesRepository;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.CalculationPersistenceService;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.CorrectionPersistenceService;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.SurveyPersistenceService;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkFilesServiceTest {

	@Mock
	private WorkFilesRepository filesRepository;
	@Mock
	private SurveyPersistenceService surveyPersistenceService;
	@Mock
	private CalculationPersistenceService calculationPersistenceService;
	@Mock
	private CorrectionPersistenceService correctionPersistenceService;
	@Mock
	private ApplicationEventPublisher eventPublisher;
	@Mock
	private DatabaseTransactionExecutor transactionExecutor;

	private WorkFilesService service;

	@BeforeEach
	void setUp() {
		lenient().when(transactionExecutor.execute(any()))
				.thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get());
		lenient().when(transactionExecutor.executeReadOnly(any()))
				.thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get());

		service = new WorkFilesService(
				filesRepository,
				surveyPersistenceService,
				calculationPersistenceService,
				correctionPersistenceService,
				eventPublisher,
				transactionExecutor
		);
	}

	// Проверка разбора, сохранения всех трёх файлов и публикации события анализа
	@Test
	void shouldParseAndPersistAllThreeFilesWithSingleBaseFilename() throws Exception {
		MockMultipartFile srvFile = loadMultipart("surveyFile", "work2.srv", "/srv/srv2.srv");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.crm", "/crm/crm2.crm");

		when(surveyPersistenceService.save(any(SrvSurvey.class))).thenReturn(77L);

		Long workId = service.saveFiles(srvFile, prmFile, crmFile);

		assertEquals(77L, workId);
		verify(surveyPersistenceService).save(any(SrvSurvey.class));
		verify(calculationPersistenceService).save(eq(77L), any(SrvSurvey.class), any(PrmCalculation.class));
		verify(correctionPersistenceService).save(eq(77L), any(SrvSurvey.class), any(CrmCorrection.class));

		ArgumentCaptor<WorkFiles> filesCaptor = ArgumentCaptor.forClass(WorkFiles.class);
		verify(filesRepository).save(filesCaptor.capture());
		assertEquals("work2", filesCaptor.getValue().getFilename());

		verify(eventPublisher).publishEvent(new WorkAnalysisRequestedEvent(77L));
	}

	// Проверка отказа до открытия транзакции БД при ошибке парсинга CRM
	@Test
	void shouldFailBeforeAnyPersistenceWhenCrmIsInvalid() throws Exception {
		MockMultipartFile srvFile = loadMultipart("surveyFile", "work2.srv", "/srv/srv2.srv");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile brokenCrm = new MockMultipartFile(
				"correctionFile", "work2.crm", "application/octet-stream", new byte[]{1, 2, 3}
		);

		assertThrows(CrmParsingException.class, () -> service.saveFiles(srvFile, prmFile, brokenCrm));
		verifyNoInteractions(
				transactionExecutor,
				surveyPersistenceService,
				calculationPersistenceService,
				correctionPersistenceService,
				filesRepository,
				eventPublisher
		);
	}

	// Проверка остановки сохранения файлов и публикации события при сбое валидации проекта
	@Test
	void shouldNotSaveWorkFilesWhenCalculationValidationFails() throws Exception {
		MockMultipartFile srvFile = loadMultipart("surveyFile", "work1.srv", "/srv/srv.srv");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work1.prm", "/prm/prm.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work1.crm", "/crm/crm.crm");

		when(surveyPersistenceService.save(any(SrvSurvey.class))).thenReturn(88L);
		doThrow(new PrmParsingException("mismatch"))
				.when(calculationPersistenceService)
				.save(eq(88L), any(SrvSurvey.class), any(PrmCalculation.class));

		assertThrows(PrmParsingException.class, () -> service.saveFiles(srvFile, prmFile, crmFile));
		verifyNoInteractions(
				correctionPersistenceService,
				filesRepository,
				eventPublisher
		);
	}

	// Проверка приёма расширений в верхнем регистре при совпадении базового имени
	@Test
	void shouldAcceptUppercaseExtensionsWithMatchingCaseSensitiveBaseName() throws Exception {
		MockMultipartFile srvFile = loadMultipart("surveyFile", "work2.SRV", "/srv/srv2.srv");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.PRM", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.CRM", "/crm/crm2.crm");

		when(surveyPersistenceService.save(any(SrvSurvey.class))).thenReturn(99L);

		Long workId = service.saveFiles(srvFile, prmFile, crmFile);

		assertEquals(99L, workId);
		ArgumentCaptor<WorkFiles> filesCaptor = ArgumentCaptor.forClass(WorkFiles.class);
		verify(filesRepository).save(filesCaptor.capture());
		assertEquals("work2", filesCaptor.getValue().getFilename());

		verify(eventPublisher).publishEvent(new WorkAnalysisRequestedEvent(99L));
	}

	// Проверка отклонения файла с неверным расширением без обращения к БД
	@Test
	void shouldRejectWrongFileExtensionWithInvalidWorkFilesException() throws Exception {
		MockMultipartFile wrongSrv = loadMultipart("surveyFile", "work2.crm", "/crm/crm2.crm");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.crm", "/crm/crm2.crm");

		assertThrows(InvalidWorkFilesException.class, () -> service.saveFiles(wrongSrv, prmFile, crmFile));
		verifyNoInteractions(
				transactionExecutor,
				surveyPersistenceService,
				calculationPersistenceService,
				correctionPersistenceService,
				filesRepository,
				eventPublisher
		);
	}

	// Проверка отклонения файла с чужой известной сигнатурой без обращения к БД
	@Test
	void shouldRejectForeignKnownSignatureEvenWithValidExtension() throws Exception {
		MockMultipartFile spoofedSrv = loadMultipart("surveyFile", "work2.srv", "/crm/crm2.crm");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.crm", "/crm/crm2.crm");

		assertThrows(InvalidWorkFilesException.class, () -> service.saveFiles(spoofedSrv, prmFile, crmFile));
		verifyNoInteractions(
				transactionExecutor,
				surveyPersistenceService,
				calculationPersistenceService,
				correctionPersistenceService,
				filesRepository,
				eventPublisher
		);
	}

	// Проверка отклонения пустого файла без обращения к БД
	@Test
	void shouldRejectEmptyFileWithInvalidWorkFilesException() throws Exception {
		MockMultipartFile emptySrv = new MockMultipartFile(
				"surveyFile", "work2.srv", "application/octet-stream", new byte[0]
		);
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.crm", "/crm/crm2.crm");

		assertThrows(InvalidWorkFilesException.class, () -> service.saveFiles(emptySrv, prmFile, crmFile));
		verifyNoInteractions(
				transactionExecutor,
				surveyPersistenceService,
				calculationPersistenceService,
				correctionPersistenceService,
				filesRepository,
				eventPublisher
		);
	}

	// Проверка отклонения файлов с несовпадающими именами или разным регистром
	@Test
	void shouldRejectMismatchedOrDifferentCaseFilenames() throws Exception {
		MockMultipartFile srvFile = loadMultipart("surveyFile", "Work2.srv", "/srv/srv2.srv");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.crm", "/crm/crm2.crm");

		assertThrows(InvalidWorkFilesException.class, () -> service.saveFiles(srvFile, prmFile, crmFile));
		verifyNoInteractions(
				transactionExecutor,
				surveyPersistenceService,
				calculationPersistenceService,
				correctionPersistenceService,
				filesRepository,
				eventPublisher
		);
	}

	// Проверка восстановления расширений при скачивании отдельных файлов и ZIP-архива
	@Test
	void shouldRestoreExtensionOnDownloadAndArchive() throws Exception {
		WorkFiles stored = new WorkFiles(
				10L,
				"#83000235",
				new byte[]{1},
				new byte[]{2},
				new byte[]{3}
		);
		when(filesRepository.findById(10L)).thenReturn(Optional.of(stored));

		DownloadFileResponse survey = service.getFile(10L, "survey");
		DownloadFileResponse calc = service.getFile(10L, "calculation");
		DownloadFileResponse work = service.getFile(10L, "work");

		assertEquals("#83000235.srv", survey.filename());
		assertEquals("#83000235.prm", calc.filename());
		assertEquals("#83000235.crm", work.filename());
		assertThrows(InvalidFileTypeException.class, () -> service.getFile(10L, "unknown"));

		byte[] zipBytes = service.getFilesArchive(10L);
		Set<String> entryNames = new HashSet<>();
		try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
			ZipEntry entry;
			while ((entry = zis.getNextEntry()) != null) {
				entryNames.add(entry.getName());
			}
		}
		assertEquals(Set.of("#83000235.srv", "#83000235.prm", "#83000235.crm"), entryNames);
	}

	// Проверка проброса ServiceUnavailableException при недоступности БД в операциях записи и чтения
	@Test
	void shouldPropagateServiceUnavailableWhenDatabaseIsDown() throws Exception {
		MockMultipartFile srvFile = loadMultipart("surveyFile", "work2.srv", "/srv/srv2.srv");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.crm", "/crm/crm2.crm");

		when(transactionExecutor.execute(any())).thenThrow(ServiceUnavailableException.database());
		when(transactionExecutor.executeReadOnly(any())).thenThrow(ServiceUnavailableException.database());

		assertThrows(ServiceUnavailableException.class, () -> service.saveFiles(srvFile, prmFile, crmFile));
		assertThrows(ServiceUnavailableException.class, () -> service.getWorkFilesInfo(10L));
		assertThrows(ServiceUnavailableException.class, () -> service.getFile(10L, "survey"));
		assertThrows(ServiceUnavailableException.class, () -> service.getFilesArchive(10L));
	}

	private MockMultipartFile loadMultipart(String partName, String filename, String resourcePath) throws Exception {
		try (InputStream input = getClass().getResourceAsStream(resourcePath)) {
			if (input == null) {
				throw new IllegalStateException("Test file not found: " + resourcePath);
			}
			return new MockMultipartFile(partName, filename, "application/octet-stream", input.readAllBytes());
		}
	}
}