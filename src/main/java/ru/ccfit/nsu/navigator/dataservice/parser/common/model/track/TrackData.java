package ru.ccfit.nsu.navigator.dataservice.parser.common.model.track;

import java.util.Objects;
import java.util.Optional;

public record TrackData(
		String trackNumber,
		TrackPosition begin,
		TrackPosition end,
		short administrativeCode,
		RailwayData railway,
		DirectionData direction,
		MainTrackData mainTrack,
		PeregonData peregon,
		StationData station1,
		StationPositionData stationPosition1,
		StationData station2,
		StationPositionData stationPosition2
) {
	// Сверка метаданных участка без учёта границ пикетажа
	public boolean hasSameMetadata(TrackData other) {
		return findMetadataMismatch(other).isEmpty();
	}

	// Поиск первого несовпадающего поля метаданных участка
	public Optional<String> findMetadataMismatch(TrackData other) {
		if (other == null) {
			return Optional.of("other track is null");
		}
		if (administrativeCode != other.administrativeCode) {
			return Optional.of("administrativeCode (" + administrativeCode + " != " + other.administrativeCode + ")");
		}
		if (!Objects.equals(trackNumber, other.trackNumber)) {
			return Optional.of("trackNumber (" + trackNumber + " != " + other.trackNumber + ")");
		}
		if (!Objects.equals(railway, other.railway)) {
			return Optional.of("railway (" + railway + " != " + other.railway + ")");
		}
		if (!Objects.equals(direction, other.direction)) {
			return Optional.of("direction (" + direction + " != " + other.direction + ")");
		}
		if (!Objects.equals(mainTrack, other.mainTrack)) {
			return Optional.of("mainTrack (" + mainTrack + " != " + other.mainTrack + ")");
		}
		if (!Objects.equals(peregon, other.peregon)) {
			return Optional.of("peregon (" + peregon + " != " + other.peregon + ")");
		}
		if (!Objects.equals(station1, other.station1)) {
			return Optional.of("station1 (" + station1 + " != " + other.station1 + ")");
		}
		if (!Objects.equals(stationPosition1, other.stationPosition1)) {
			return Optional.of("stationPosition1 (" + stationPosition1 + " != " + other.stationPosition1 + ")");
		}
		if (!Objects.equals(station2, other.station2)) {
			return Optional.of("station2 (" + station2 + " != " + other.station2 + ")");
		}
		if (!Objects.equals(stationPosition2, other.stationPosition2)) {
			return Optional.of("stationPosition2 (" + stationPosition2 + " != " + other.stationPosition2 + ")");
		}
		return Optional.empty();
	}
}