package ru.ccfit.nsu.navigator.dataservice.service.upload;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidWorkFilesException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

// Валидация загружаемого комплекта файлов до запуска двоичного разбора
@Service
public class WorkFilesValidator {

	private static final int SIGNATURE_LENGTH = 6;
	private static final ExpectedFileSpec SURVEY_SPEC = new ExpectedFileSpec("surveyFile", ".srv", "NavSRV");
	private static final ExpectedFileSpec CALCULATION_SPEC = new ExpectedFileSpec("calculationFile", ".prm", "NavPRM");
	private static final ExpectedFileSpec CORRECTION_SPEC = new ExpectedFileSpec("correctionFile", ".crm", "NavCRM");
	private static final Set<String> KNOWN_SIGNATURES = Set.of(
			SURVEY_SPEC.signature(),
			CALCULATION_SPEC.signature(),
			CORRECTION_SPEC.signature()
	);

	// Проверка непустоты, расширений, совпадения имён и известных сигнатур файлов
	public ValidatedWorkFiles validate(
			MultipartFile surveyFile,
			MultipartFile calculationFile,
			MultipartFile correctionFile
	) throws IOException {
		String surveyBaseName = extractAndValidateBaseFilename(surveyFile, SURVEY_SPEC);
		String calculationBaseName = extractAndValidateBaseFilename(calculationFile, CALCULATION_SPEC);
		String correctionBaseName = extractAndValidateBaseFilename(correctionFile, CORRECTION_SPEC);

		if (!Objects.equals(surveyBaseName, calculationBaseName)
				|| !Objects.equals(surveyBaseName, correctionBaseName)) {
			throw InvalidWorkFilesException.mismatchedFilenames(
					surveyFile.getOriginalFilename(),
					calculationFile.getOriginalFilename(),
					correctionFile.getOriginalFilename()
			);
		}

		byte[] surveyBytes = surveyFile.getBytes();
		byte[] calculationBytes = calculationFile.getBytes();
		byte[] correctionBytes = correctionFile.getBytes();

		validateKnownSignature(surveyBytes, SURVEY_SPEC);
		validateKnownSignature(calculationBytes, CALCULATION_SPEC);
		validateKnownSignature(correctionBytes, CORRECTION_SPEC);

		return new ValidatedWorkFiles(
				surveyBaseName,
				surveyBytes,
				calculationBytes,
				correctionBytes
		);
	}

	// Проверка непустоты файла, расширения и выделение базового имени без пути и формата
	private String extractAndValidateBaseFilename(MultipartFile file, ExpectedFileSpec spec) {
		if (file == null || file.isEmpty()) {
			throw InvalidWorkFilesException.emptyFile(spec.partName(), spec.extension());
		}

		String originalFilename = file.getOriginalFilename();
		if (originalFilename == null || originalFilename.isBlank()) {
			throw InvalidWorkFilesException.invalidExtension(spec.partName(), spec.extension(), "");
		}

		String shortFilename = stripPath(originalFilename);
		String lowerFilename = shortFilename.toLowerCase(Locale.ROOT);
		if (!lowerFilename.endsWith(spec.extension())) {
			throw InvalidWorkFilesException.invalidExtension(spec.partName(), spec.extension(), originalFilename);
		}

		String baseName = shortFilename.substring(0, shortFilename.length() - spec.extension().length());
		if (baseName.isBlank() || baseName.equals(".") || baseName.equals("..")) {
			throw InvalidWorkFilesException.invalidExtension(spec.partName(), spec.extension(), originalFilename);
		}

		return baseName;
	}

	// Проверка первых байт на наличие известной сигнатуры другого формата
	private void validateKnownSignature(byte[] bytes, ExpectedFileSpec spec) {
		if (bytes.length < SIGNATURE_LENGTH) {
			return;
		}

		String actualSignature = new String(bytes, 0, SIGNATURE_LENGTH, StandardCharsets.US_ASCII);
		if (KNOWN_SIGNATURES.contains(actualSignature) && !actualSignature.equals(spec.signature())) {
			throw InvalidWorkFilesException.unexpectedSignature(
					spec.partName(),
					spec.extension(),
					spec.signature(),
					actualSignature
			);
		}
	}

	private String stripPath(String filename) {
		String normalized = filename.replace('\\', '/');
		return normalized.substring(normalized.lastIndexOf('/') + 1);
	}

	private record ExpectedFileSpec(String partName, String extension, String signature) {
	}
}