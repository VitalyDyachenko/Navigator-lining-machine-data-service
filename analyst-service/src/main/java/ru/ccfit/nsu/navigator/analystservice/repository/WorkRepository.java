package ru.ccfit.nsu.navigator.analystservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.ccfit.nsu.navigator.analystservice.entity.work.Work;

// Репозиторий доступа к таблице работ
public interface WorkRepository extends JpaRepository<Work, Long> {
}