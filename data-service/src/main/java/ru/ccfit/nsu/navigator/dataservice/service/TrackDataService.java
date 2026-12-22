package ru.ccfit.nsu.navigator.dataservice.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ccfit.nsu.navigator.dataservice.dto.TrackSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.TracksResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

import java.util.List;

// Сервис чтения справочника перегонов и путей с выполненными работами
@Service
@Transactional(readOnly = true)
public class TrackDataService {

	private final WorkRepository workRepository;

	public TrackDataService(WorkRepository workRepository) {
		this.workRepository = workRepository;
	}

	// Получение списка уникальных пар перегона и номера пути для фильтрации
	public TracksResponse getTracks() {
		List<TrackSummaryResponse> tracks = workRepository
				.findDistinctDoneWorkTracks(WorkStatus.DONE)
				.stream()
				.map(track -> new TrackSummaryResponse(track.peregon(), track.trackNumber()))
				.toList();
		return new TracksResponse(tracks);
	}
}