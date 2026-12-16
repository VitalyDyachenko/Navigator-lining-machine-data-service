package ru.ccfit.nsu.navigator.dataservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ccfit.nsu.navigator.dataservice.dto.TrackSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.TracksResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackDataServiceTest {

	@Mock
	private WorkRepository workRepository;

	private TrackDataService service;

	@BeforeEach
	void setUp() {
		service = new TrackDataService(workRepository);
	}

	// Проверка выдачи списка уникальных пар перегона и номера пути
	@Test
	void getTracks_shouldReturnUniqueTracks() {
		List<TrackSummaryResponse> trackRows = List.of(
				new TrackSummaryResponse("ТЯГУН - АЛАМБАЙ", "1"),
				new TrackSummaryResponse("ТЯГУН - АЛАМБАЙ", "2")
		);
		when(workRepository.findDistinctDoneWorkTracks(WorkStatus.DONE)).thenReturn(trackRows);

		TracksResponse tracks = service.getTracks();

		assertEquals(trackRows, tracks.tracks());
		verify(workRepository).findDistinctDoneWorkTracks(WorkStatus.DONE);
	}
}