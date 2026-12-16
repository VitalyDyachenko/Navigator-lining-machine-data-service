package ru.ccfit.nsu.navigator.dataservice.service.persistence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkFiles;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmCorrection;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmCalculation;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkFilesRepository;
import ru.ccfit.nsu.navigator.dataservice.service.upload.ParsedWorkFiles;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkPersistenceServiceTest {

	@Mock
	private SurveyPersistenceService surveyPersistenceService;
	@Mock
	private CalculationPersistenceService calculationPersistenceService;
	@Mock
	private CorrectionPersistenceService correctionPersistenceService;
	@Mock
	private WorkFilesRepository filesRepository;

	private WorkPersistenceService service;

	@BeforeEach
	void setUp() {
		service = new WorkPersistenceService(
				surveyPersistenceService,
				calculationPersistenceService,
				correctionPersistenceService,
				filesRepository
		);
	}

	// Проверка последовательного сохранения всех сущностей и исходных файлов работы
	@Test
	void shouldSaveAllPartsAndWorkFilesWithGeneratedWorkId() {
		byte[] srvBytes = new byte[]{1};
		byte[] prmBytes = new byte[]{2};
		byte[] crmBytes = new byte[]{3};
		SrvSurvey survey = new SrvSurvey(null, Map.of(), List.of(), List.of(), null);
		PrmCalculation calculation = new PrmCalculation(null, Map.of(), null, List.of(), List.of());
		CrmCorrection correction = new CrmCorrection(null, List.of());

		ParsedWorkFiles work = new ParsedWorkFiles(
				"work2",
				srvBytes,
				prmBytes,
				crmBytes,
				survey,
				calculation,
				correction
		);

		when(surveyPersistenceService.save(survey)).thenReturn(77L);

		Long workId = service.save(work);

		assertEquals(77L, workId);

		InOrder order = inOrder(
				surveyPersistenceService,
				calculationPersistenceService,
				correctionPersistenceService,
				filesRepository
		);
		order.verify(surveyPersistenceService).save(survey);
		order.verify(calculationPersistenceService).save(77L, calculation);
		order.verify(correctionPersistenceService).save(77L, correction);

		ArgumentCaptor<WorkFiles> filesCaptor = ArgumentCaptor.forClass(WorkFiles.class);
		order.verify(filesRepository).save(filesCaptor.capture());

		WorkFiles savedFiles = filesCaptor.getValue();
		assertEquals(77L, savedFiles.getId());
		assertEquals("work2", savedFiles.getFilename());
		assertArrayEquals(srvBytes, savedFiles.getSurveyFile());
		assertArrayEquals(prmBytes, savedFiles.getCalculationFile());
		assertArrayEquals(crmBytes, savedFiles.getWorkFile());
		verify(filesRepository).save(savedFiles);
	}
}