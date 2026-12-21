package ru.ccfit.nsu.navigator.dataservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidWorkFilesException;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.CrmParsingException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.PrmParsingException;
import ru.ccfit.nsu.navigator.dataservice.messaging.WorkAnalysisRequestedEvent;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmCorrection;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmCalculation;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;
import ru.ccfit.nsu.navigator.dataservice.persistence.DatabaseTransactionExecutor;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.WorkPersistenceData;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.WorkPersistenceService;
import ru.ccfit.nsu.navigator.dataservice.service.upload.ParsedWorkFiles;
import ru.ccfit.nsu.navigator.dataservice.service.upload.ValidatedWorkFiles;
import ru.ccfit.nsu.navigator.dataservice.service.upload.WorkFilesParser;
import ru.ccfit.nsu.navigator.dataservice.service.upload.WorkFilesValidator;
import ru.ccfit.nsu.navigator.dataservice.service.upload.WorkValidator;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkUploadServiceTest {
	@Mock
	private WorkFilesValidator filesValidator;
	@Mock
	private WorkFilesParser filesParser;
	@Mock
	private WorkValidator workValidator;
	@Mock
	private WorkPersistenceService workPersistenceService;
	@Mock
	private ApplicationEventPublisher eventPublisher;
	@Mock
	private DatabaseTransactionExecutor transactionExecutor;

	private WorkUploadService service;

	@BeforeEach
	void setUp() {
		lenient().when(transactionExecutor.execute(any()))
				.thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get());
		service = new WorkUploadService(
				filesValidator,
				filesParser,
				workValidator,
				workPersistenceService,
				eventPublisher,
				transactionExecutor
		);
	}

	// Проверка полного цикла валидации, парсинга, сохранения и публикации события анализа
	@Test
	void shouldOrchestrateValidationParsingPersistenceAndEventPublishing() throws Exception {
		MockMultipartFile srvFile = new MockMultipartFile("surveyFile", "work2.srv", "application/octet-stream", new byte[]{1});
		MockMultipartFile prmFile = new MockMultipartFile("calculationFile", "work2.prm", "application/octet-stream", new byte[]{2});
		MockMultipartFile crmFile = new MockMultipartFile("correctionFile", "work2.crm", "application/octet-stream", new byte[]{3});
		ValidatedWorkFiles validated = new ValidatedWorkFiles("work2", new byte[]{1}, new byte[]{2}, new byte[]{3});
		ParsedWorkFiles parsed = createParsedWorkFiles("work2");
		WorkPersistenceData expectedData = new WorkPersistenceData(
				parsed.baseFilename(),
				parsed.surveyBytes(),
				parsed.calculationBytes(),
				parsed.correctionBytes(),
				parsed.survey(),
				parsed.calculation(),
				parsed.correction()
		);
		when(filesValidator.validate(srvFile, prmFile, crmFile)).thenReturn(validated);
		when(filesParser.parse(validated)).thenReturn(parsed);
		when(workPersistenceService.save(expectedData)).thenReturn(77L);

		Long workId = service.saveFiles(srvFile, prmFile, crmFile);

		assertEquals(77L, workId);
		InOrder order = inOrder(filesValidator, filesParser, workValidator, transactionExecutor, workPersistenceService, eventPublisher);
		order.verify(filesValidator).validate(srvFile, prmFile, crmFile);
		order.verify(filesParser).parse(validated);
		order.verify(workValidator).validate(parsed);
		order.verify(transactionExecutor).execute(any());
		order.verify(workPersistenceService).save(expectedData);
		order.verify(eventPublisher).publishEvent(new WorkAnalysisRequestedEvent(77L));
	}

	// Проверка остановки до парсинга и БД при ошибке валидации комплекта файлов
	@Test
	void shouldStopBeforeParsingAndTransactionWhenFilesValidationFails() throws Exception {
		MockMultipartFile srvFile = new MockMultipartFile("surveyFile", "bad.txt", "application/octet-stream", new byte[]{1});
		MockMultipartFile prmFile = new MockMultipartFile("calculationFile", "bad.prm", "application/octet-stream", new byte[]{2});
		MockMultipartFile crmFile = new MockMultipartFile("correctionFile", "bad.crm", "application/octet-stream", new byte[]{3});
		when(filesValidator.validate(srvFile, prmFile, crmFile))
				.thenThrow(InvalidWorkFilesException.invalidExtension("surveyFile", ".srv", "bad.txt"));

		assertThrows(InvalidWorkFilesException.class, () -> service.saveFiles(srvFile, prmFile, crmFile));

		verifyNoInteractions(filesParser, workValidator, transactionExecutor, workPersistenceService, eventPublisher);
	}

	// Проверка остановки до валидации модели и БД при ошибке парсинга
	@Test
	void shouldStopBeforeWorkValidationAndTransactionWhenParsingFails() throws Exception {
		MockMultipartFile srvFile = new MockMultipartFile("surveyFile", "work2.srv", "application/octet-stream", new byte[]{1});
		MockMultipartFile prmFile = new MockMultipartFile("calculationFile", "work2.prm", "application/octet-stream", new byte[]{2});
		MockMultipartFile crmFile = new MockMultipartFile("correctionFile", "work2.crm", "application/octet-stream", new byte[]{3});
		ValidatedWorkFiles validated = new ValidatedWorkFiles("work2", new byte[]{1}, new byte[]{2}, new byte[]{3});
		when(filesValidator.validate(srvFile, prmFile, crmFile)).thenReturn(validated);
		when(filesParser.parse(validated)).thenThrow(new CrmParsingException("broken crm"));

		assertThrows(CrmParsingException.class, () -> service.saveFiles(srvFile, prmFile, crmFile));

		verifyNoInteractions(workValidator, transactionExecutor, workPersistenceService, eventPublisher);
	}

	// Проверка остановки до открытия транзакции БД при ошибке семантической валидации
	@Test
	void shouldStopBeforeTransactionWhenWorkValidationFails() throws Exception {
		MockMultipartFile srvFile = new MockMultipartFile("surveyFile", "work1.srv", "application/octet-stream", new byte[]{1});
		MockMultipartFile prmFile = new MockMultipartFile("calculationFile", "work1.prm", "application/octet-stream", new byte[]{2});
		MockMultipartFile crmFile = new MockMultipartFile("correctionFile", "work1.crm", "application/octet-stream", new byte[]{3});
		ValidatedWorkFiles validated = new ValidatedWorkFiles("work1", new byte[]{1}, new byte[]{2}, new byte[]{3});
		ParsedWorkFiles parsed = createParsedWorkFiles("work1");
		when(filesValidator.validate(srvFile, prmFile, crmFile)).thenReturn(validated);
		when(filesParser.parse(validated)).thenReturn(parsed);
		doThrow(new PrmParsingException("mismatch")).when(workValidator).validate(parsed);

		assertThrows(PrmParsingException.class, () -> service.saveFiles(srvFile, prmFile, crmFile));

		verifyNoInteractions(transactionExecutor, workPersistenceService, eventPublisher);
	}

	// Проверка проброса ServiceUnavailableException при недоступности БД во время сохранения
	@Test
	void shouldPropagateServiceUnavailableWhenDatabaseIsDown() throws Exception {
		MockMultipartFile srvFile = new MockMultipartFile("surveyFile", "work2.srv", "application/octet-stream", new byte[]{1});
		MockMultipartFile prmFile = new MockMultipartFile("calculationFile", "work2.prm", "application/octet-stream", new byte[]{2});
		MockMultipartFile crmFile = new MockMultipartFile("correctionFile", "work2.crm", "application/octet-stream", new byte[]{3});
		ValidatedWorkFiles validated = new ValidatedWorkFiles("work2", new byte[]{1}, new byte[]{2}, new byte[]{3});
		ParsedWorkFiles parsed = createParsedWorkFiles("work2");
		when(filesValidator.validate(srvFile, prmFile, crmFile)).thenReturn(validated);
		when(filesParser.parse(validated)).thenReturn(parsed);
		doThrow(ServiceUnavailableException.database()).when(transactionExecutor).execute(any());

		assertThrows(ServiceUnavailableException.class, () -> service.saveFiles(srvFile, prmFile, crmFile));

		verifyNoInteractions(workPersistenceService, eventPublisher);
	}

	// Создание тестового результата разбора с пустыми моделями
	private ParsedWorkFiles createParsedWorkFiles(String baseFilename) {
		return new ParsedWorkFiles(
				baseFilename,
				new byte[]{1},
				new byte[]{2},
				new byte[]{3},
				new SrvSurvey(null, Map.of(), List.of(), List.of(), null),
				new PrmCalculation(null, Map.of(), null, List.of(), List.of()),
				new CrmCorrection(null, List.of())
		);
	}
}