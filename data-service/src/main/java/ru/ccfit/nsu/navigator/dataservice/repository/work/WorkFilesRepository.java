package ru.ccfit.nsu.navigator.dataservice.repository.work;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkFiles;

import java.util.Optional;

// Репозиторий доступа к таблице исходных файлов работ
public interface WorkFilesRepository extends JpaRepository<WorkFiles, Long> {

    @Query("""
			SELECT new ru.ccfit.nsu.navigator.dataservice.repository.work.WorkFilesInfoData(
				f.id,
				f.filename
			)
			FROM WorkFiles f
			WHERE f.id = :id
			""")
    Optional<WorkFilesInfoData> findFilesInfoById(@Param("id") Long id);
}