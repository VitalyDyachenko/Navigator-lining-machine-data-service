package ru.ccfit.nsu.navigator.dataservice.service.upload;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidWorkFilesException;

import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WorkFilesValidatorTest {

	private final WorkFilesValidator validator = new WorkFilesValidator();

	// Проверка приёма расширений в верхнем регистре при совпадении базового имени
	@Test
	void shouldAcceptUppercaseExtensionsWithMatchingCaseSensitiveBaseName() throws Exception {
		MockMultipartFile srvFile = loadMultipart("surveyFile", "work2.SRV", "/srv/srv2.srv");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.PRM", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.CRM", "/crm/crm2.crm");

		ValidatedWorkFiles result = validator.validate(srvFile, prmFile, crmFile);

		assertEquals("work2", result.baseFilename());
		assertArrayEquals(srvFile.getBytes(), result.surveyBytes());
		assertArrayEquals(prmFile.getBytes(), result.calculationBytes());
		assertArrayEquals(crmFile.getBytes(), result.correctionBytes());
	}

	// Проверка отклонения файла с неверным расширением
	@Test
	void shouldRejectWrongFileExtensionWithInvalidWorkFilesException() throws Exception {
		MockMultipartFile wrongSrv = loadMultipart("surveyFile", "work2.crm", "/crm/crm2.crm");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.crm", "/crm/crm2.crm");

		assertThrows(InvalidWorkFilesException.class, () -> validator.validate(wrongSrv, prmFile, crmFile));
	}

	// Проверка отклонения файла с чужой известной сигнатурой
	@Test
	void shouldRejectForeignKnownSignatureEvenWithValidExtension() throws Exception {
		MockMultipartFile spoofedSrv = loadMultipart("surveyFile", "work2.srv", "/crm/crm2.crm");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.crm", "/crm/crm2.crm");

		assertThrows(InvalidWorkFilesException.class, () -> validator.validate(spoofedSrv, prmFile, crmFile));
	}

	// Проверка отклонения пустого файла
	@Test
	void shouldRejectEmptyFileWithInvalidWorkFilesException() throws Exception {
		MockMultipartFile emptySrv = new MockMultipartFile(
				"surveyFile", "work2.srv", "application/octet-stream", new byte[0]
		);
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.crm", "/crm/crm2.crm");

		assertThrows(InvalidWorkFilesException.class, () -> validator.validate(emptySrv, prmFile, crmFile));
	}

	// Проверка отклонения файлов с несовпадающими именами или разным регистром
	@Test
	void shouldRejectMismatchedOrDifferentCaseFilenames() throws Exception {
		MockMultipartFile srvFile = loadMultipart("surveyFile", "Work2.srv", "/srv/srv2.srv");
		MockMultipartFile prmFile = loadMultipart("calculationFile", "work2.prm", "/prm/prm2.prm");
		MockMultipartFile crmFile = loadMultipart("correctionFile", "work2.crm", "/crm/crm2.crm");

		assertThrows(InvalidWorkFilesException.class, () -> validator.validate(srvFile, prmFile, crmFile));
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