package ru.ccfit.nsu.navigator.dataservice.service.persistence;

import org.springframework.stereotype.Service;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.Machine;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.MachineParams;
import ru.ccfit.nsu.navigator.dataservice.entity.railway.*;
import ru.ccfit.nsu.navigator.dataservice.entity.survey.Survey;
import ru.ccfit.nsu.navigator.dataservice.entity.work.Work;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.SrvParsingException;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.MachineData;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.SurveyFlags;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.track.StationPositionData;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.track.TrackData;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvHeader;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.vpiH.SrvTripId;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.vpiH.SrvVpiHeader;
import ru.ccfit.nsu.navigator.dataservice.repository.railway.StationPositionRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.survey.SurveyRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

import java.util.List;

@Service
public class SurveyPersistenceService {

    private final WorkRepository workRepository;
    private final SurveyRepository surveyRepository;
    private final MachinePersistenceService machinePersistenceService;
    private final SurveyVpiPersistenceService vpiPersistenceService;
    private final SurveyDataPersistenceService dataPersistenceService;
    private final RailwayPersistenceService railwayPersistenceService;
    private final StationPositionRepository stationPositionRepository;

    public SurveyPersistenceService(
            WorkRepository workRepository,
            SurveyRepository surveyRepository,
            MachinePersistenceService machinePersistenceService,
            SurveyVpiPersistenceService vpiPersistenceService,
            SurveyDataPersistenceService dataPersistenceService,
            RailwayPersistenceService railwayPersistenceService,
            StationPositionRepository stationPositionRepository
    ) {
        this.workRepository = workRepository;
        this.surveyRepository = surveyRepository;
        this.machinePersistenceService = machinePersistenceService;
        this.vpiPersistenceService = vpiPersistenceService;
        this.dataPersistenceService = dataPersistenceService;
        this.railwayPersistenceService = railwayPersistenceService;
        this.stationPositionRepository = stationPositionRepository;
    }

    public Long save(SrvSurvey source) {
        SrvHeader header = source.header();
        MachineData sourceMachine = header.machine();

        Machine machine = machinePersistenceService.getOrCreateMachine(sourceMachine);
        MachineParams params = machinePersistenceService.getOrCreateMachineParams(machine, sourceMachine);

        TrackData track = header.track();
        validateTrackReferences(track);

        Railway railway = railwayPersistenceService.getOrCreateRailway(track.railway());
        Direction direction = railwayPersistenceService.getOrCreateDirection(
                track.direction(), railway
        );

        Station firstStation = railwayPersistenceService.getOrCreateStation(track.station1());
        Station secondStation = railwayPersistenceService.getOrCreateStation(track.station2());

        MainTrack mainTrack = railwayPersistenceService.getOrCreateMainTrack(
                track.mainTrack(), direction
        );

        Peregon peregon = railwayPersistenceService.getOrCreatePeregon(
                track.peregon(), direction, firstStation, secondStation
        );

        Work work = saveWork(header, machine, mainTrack, peregon);

        saveStationPositions(
                work.getId(),
                track,
                firstStation,
                secondStation
        );

        saveSurvey(work, params, header);

        vpiPersistenceService.save(work.getId(), source.vpiData());
        dataPersistenceService.save(work.getId(), source);

        return work.getId();
    }

    private void validateTrackReferences(TrackData track) {
        int directionId = track.direction().sourceId();

        if (track.mainTrack().directionSourceId() != 0
                && track.mainTrack().directionSourceId() != directionId) {
            throw new SrvParsingException(
                    "Inconsistent railway references in SRV: mainTrack.directionSourceId="
                            + track.mainTrack().directionSourceId()
                            + " does not match direction.sourceId=" + directionId
            );
        }

        if (track.peregon().directionSourceId() != directionId) {
            throw new SrvParsingException(
                    "Inconsistent railway references in SRV: peregon.directionSourceId="
                            + track.peregon().directionSourceId()
                            + " does not match direction.sourceId=" + directionId
            );
        }

        if (track.peregon().startStationSourceId() != track.station1().sourceId()) {
            throw new SrvParsingException(
                    "Inconsistent railway references in SRV: peregon.startStationSourceId="
                            + track.peregon().startStationSourceId()
                            + " does not match station1.sourceId=" + track.station1().sourceId()
            );
        }

        if (track.peregon().endStationSourceId() != track.station2().sourceId()) {
            throw new SrvParsingException(
                    "Inconsistent railway references in SRV: peregon.endStationSourceId="
                            + track.peregon().endStationSourceId()
                            + " does not match station2.sourceId=" + track.station2().sourceId()
            );
        }

        validateStationPositionReferences(
                track.stationPosition1(),
                track.station1().sourceId(),
                track.mainTrack().sourceId(),
                "STANKM1"
        );

        validateStationPositionReferences(
                track.stationPosition2(),
                track.station2().sourceId(),
                track.mainTrack().sourceId(),
                "STANKM2"
        );
    }

    private void validateStationPositionReferences(
            StationPositionData position,
            int expectedStationSourceId,
            int expectedMainTrackSourceId,
            String positionName
    ) {
        if (position.stationSourceId() != expectedStationSourceId) {
            throw new SrvParsingException(
                    positionName + ": station source ID mismatch (actual="
                            + position.stationSourceId()
                            + ", expected=" + expectedStationSourceId + ")"
            );
        }

        if (position.mainTrackSourceId() != expectedMainTrackSourceId) {
            throw new SrvParsingException(
                    positionName + ": main track source ID mismatch (actual="
                            + position.mainTrackSourceId()
                            + ", expected=" + expectedMainTrackSourceId + ")"
            );
        }
    }
    private Work saveWork(SrvHeader header, Machine machine,
                          MainTrack mainTrack, Peregon peregon) {
        TrackData track = header.track();
        Work work = Work.createPending();

        work.setMachine(machine);
        work.setMainTrack(mainTrack);
        work.setPeregon(peregon);

        work.setTrackInfo(track.trackNumber(), track.administrativeCode());
        work.setMeasurementInfo(header.stepSizeMm(), header.stepCount());

        return workRepository.save(work);
    }

    private void saveSurvey(Work work, MachineParams params, SrvHeader header) {
        if (header.surveyTime() == null) {
            throw new SrvParsingException("Missing SRV surveyTime");
        }
        TrackData track = header.track();
        Survey survey = new Survey(
                work.getId(), params, (short) header.version(),
                header.surveyTime(), header.channelMask()
        );

        survey.setTrackRange(
                track.begin().km(), track.begin().meters(), track.begin().millimeters(),
                track.end().km(), track.end().meters(), track.end().millimeters()
        );
        setSurveyFlags(survey, header.flags());
        setSurveyTrip(survey, header.vpi());

        surveyRepository.saveAndFlush(survey);
    }

    private void setSurveyFlags(Survey survey, SurveyFlags flags) {
        int press = flags.press();

        if (press == 2) {
            throw new SrvParsingException("Unsupported press value: " + press);
        }

        survey.setFlags(
                flags.againstPicketage(),
                flags.movingBackward(),
                press == 0 || press == 3,
                press == 1 || press == 3,
                flags.shortChord(),
                (short) flags.intertrackSpace(),
                flags.markerAtFront(),
                flags.dlsEnabled()
        );
    }

    private void setSurveyTrip(Survey survey, SrvVpiHeader vpi) {
        SrvTripId trip = vpi.tripId();

        // Пропуск заполнения полей проезда ВПИ при отсутствии данных
        if (vpi.fragmentCount() == 0
                && vpi.startStep() == 0
                && trip.tripNumber() == 0
                && trip.wagonNumber() == 0
                && trip.year() == 0
                && trip.month() == 0
                && trip.railwayCode() == 0
                && trip.checkCode() == 0
                && !trip.checked()) {
            return;
        }

        survey.setTrip(
                vpi.startStep(),
                trip.tripNumber(),
                (short) trip.wagonNumber(),
                (short) trip.year(),
                (short) trip.month(),
                (short) trip.railwayCode(),
                (short) trip.checkCode(),
                trip.checked()
        );
    }

    private void saveStationPositions(
            Long workId,
            TrackData track,
            Station firstStation,
            Station secondStation
    ) {
        StationPosition firstPosition = createStationPosition(
                workId,
                (short) 1,
                firstStation,
                track.stationPosition1()
        );

        StationPosition secondPosition = createStationPosition(
                workId,
                (short) 2,
                secondStation,
                track.stationPosition2()
        );

        stationPositionRepository.saveAll(
                List.of(firstPosition, secondPosition)
        );
    }

    private StationPosition createStationPosition(
            Long workId,
            short order,
            Station station,
            StationPositionData source
    ) {
        return new StationPosition(
                workId,
                order,
                station,
                source.axisAttributeId(),
                source.axisKm(),
                source.axisM(),
                source.startKm(),
                source.startM(),
                source.endKm(),
                source.endM()
        );
    }
}