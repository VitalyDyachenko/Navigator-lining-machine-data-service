package ru.ccfit.nsu.navigator.dataservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ccfit.nsu.navigator.dataservice.dto.DownloadFileResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkFiles;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFileTypeException;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkFilesInfoData;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkFilesRepository;

import java.io.ByteArrayInputStream;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkFilesServiceTest {

	@Mock
	private WorkFilesRepository filesRepository;

	private WorkFilesService service;

	@BeforeEach
	void setUp() {
		service = new WorkFilesService(filesRepository);
	}

	// Проверка выдачи метаданных файлов работы и выброса WorkNotFoundException при их отсутствии
	@Test
	void getWorkFilesInfo_shouldReturnInfoOrThrowWhenMissing() {
		WorkFilesInfoData stored = new WorkFilesInfoData(10L, "#83000235");
		WorkFilesResponse expected = new WorkFilesResponse(10L, "#83000235");
		when(filesRepository.findFilesInfoById(10L)).thenReturn(Optional.of(stored));
		when(filesRepository.findFilesInfoById(999L)).thenReturn(Optional.empty());

		assertEquals(expected, service.getWorkFilesInfo(10L));
		assertThrows(WorkNotFoundException.class, () -> service.getWorkFilesInfo(999L));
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

	// Проверка выброса WorkNotFoundException при скачивании файла или архива несуществующей работы
	@Test
	void shouldThrowWorkNotFoundWhenWorkFilesMissing() {
		when(filesRepository.findById(999L)).thenReturn(Optional.empty());

		assertThrows(WorkNotFoundException.class, () -> service.getFile(999L, "srv"));
		assertThrows(WorkNotFoundException.class, () -> service.getFilesArchive(999L));
	}
}