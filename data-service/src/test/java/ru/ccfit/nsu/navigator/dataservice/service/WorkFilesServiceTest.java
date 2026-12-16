package ru.ccfit.nsu.navigator.dataservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import ru.ccfit.nsu.navigator.dataservice.dto.DownloadFileResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusTableResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkFiles;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFileTypeException;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidWorkFilesException;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.CrmParsingException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.PrmParsingException;
import ru.ccfit.nsu.navigator.dataservice.messaging.WorkAnalysisRequestedEvent;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmCorrection;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmCalculation;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkFilesRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.CalculationPersistenceService;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.CorrectionPersistenceService;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.SurveyPersistenceService;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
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
	private WorkRepository workRepository;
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
				workRepository,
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

		DownloadFileResponse survey = service.getFile(10L, "srv");
		DownloadFileResponse calc = service.getFile(10L, "prm");
		DownloadFileResponse work = service.getFile(10L, "crm");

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

	// Проверка расчёта UTC-границ периода, разбора статуса без учёта регистра и сборки пагинации
	@Test
	void getWorkFilesStatus_shouldConvertDatesToUtcAndMapPageMetadata() {
		List<WorkFilesStatusResponse> rows = List.of(
				new WorkFilesStatusResponse(
						Instant.parse("2025-05-10T14:30:00Z"),
						1L,
						"#83000235",
						WorkStatus.DONE,
						null,
						new BigDecimal("8.50")
				)
		);
		PageRequest pageable = PageRequest.of(1, 25);
		when(workRepository.findWorkFilesStatuses(
				Instant.parse("2025-01-01T00:00:00Z"),
				Instant.parse("2026-01-01T00:00:00Z"),
				WorkStatus.DONE,
				pageable
		)).thenReturn(new PageImpl<>(rows, pageable, 55));

		WorkFilesStatusTableResponse response = service.getWorkFilesStatus(
				LocalDate.of(2025, 1, 1),
				LocalDate.of(2025, 12, 31),
				" done ",
				1,
				25
		);

		assertEquals(rows, response.works());
		assertEquals(1, response.page());
		assertEquals(25, response.size());
		assertEquals(55L, response.totalElements());
		assertEquals(3, response.totalPages());
	}

	// Проверка вызова без периода и фильтра статуса с параметрами пагинации по умолчанию
	@Test
	void getWorkFilesStatus_whenFiltersOmitted_shouldPassNulls() {
		PageRequest pageable = PageRequest.of(0, 50);
		when(workRepository.findWorkFilesStatuses(null, null, null, pageable))
				.thenReturn(new PageImpl<>(List.of(), pageable, 0));

		WorkFilesStatusTableResponse response = service.getWorkFilesStatus(null, null, "  ", 0, 50);

		assertEquals(List.of(), response.works());
		assertEquals(0L, response.totalElements());
		assertEquals(0, response.totalPages());
	}

	// Проверка отклонения неверного периода, пагинации и неизвестного статуса без обращения к БД
	@Test
	void getWorkFilesStatus_whenParamsInvalid_shouldThrowInvalidFilterException() {
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorkFilesStatus(
						LocalDate.of(2025, 5, 10),
						LocalDate.of(2025, 5, 1),
						null,
						0,
						50
				)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorkFilesStatus(null, null, "unknown", 0, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorkFilesStatus(null, null, null, -1, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorkFilesStatus(null, null, null, 0, 0)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorkFilesStatus(null, null, null, 0, 201)
		);
		verifyNoInteractions(transactionExecutor, workRepository);
	}

	// Проверка проброса ServiceUnavailableException при недоступности БД в операциях записи и чтения
	@Test
	void shouldPropagateServiceUnavailableWhenDatabaseIsDown() throws Exception {
		MockMultipartFile srvFile = loadMultipart("surveyFile", "work2.srv", "/srv/srv2.srv");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.crm", "/crm/crm2.crm");

		doThrow(ServiceUnavailableException.database()).when(transactionExecutor).execute(any());
		doThrow(ServiceUnavailableException.database()).when(transactionExecutor).executeReadOnly(any());

		assertThrows(ServiceUnavailableException.class, () -> service.saveFiles(srvFile, prmFile, crmFile));
		assertThrows(ServiceUnavailableException.class, () -> service.getWorkFilesInfo(10L));
		assertThrows(ServiceUnavailableException.class, () -> service.getFile(10L, "srv"));
		assertThrows(ServiceUnavailableException.class, () -> service.getFilesArchive(10L));
		assertThrows(ServiceUnavailableException.class, () -> service.getWorkFilesStatus(null, null, null, 0, 50));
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