package ru.ccfit.nsu.navigator.analystservice.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.ccfit.nsu.navigator.analystservice.analyzer.ChannelAligner;
import ru.ccfit.nsu.navigator.analystservice.analyzer.ChannelDecoder;
import ru.ccfit.nsu.navigator.analystservice.analyzer.RmsCalculator;
import ru.ccfit.nsu.navigator.analystservice.repository.AnalysisDataRepository;
import ru.ccfit.nsu.navigator.analystservice.repository.AnalysisDataRepository.MeasurementChannel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
public class WorkDeviationService {

    private static final Logger log =
            LoggerFactory.getLogger(WorkDeviationService.class);

    private static final int MILLIMETERS = 1;
    private static final int SIGNED_SHORT = 3;

    private final AnalysisDataRepository repository;

    public WorkDeviationService(AnalysisDataRepository repository) {
        this.repository = repository;
    }

    public WorkDeviation calculate(Long workId) {
        var alignment = calculatePair(
                workId,
                1,
                repository.findMeasurementChannels(workId, 0),
                "alignment"
        );

        var levelMeasurements = findLevelMeasurements(workId);

        Optional<ParameterDeviation> level = Optional.empty();

        if (!levelMeasurements.isEmpty()) {
            level = calculatePair(
                    workId,
                    3,
                    levelMeasurements,
                    "level"
            );
        }

        return new WorkDeviation(alignment, level);
    }

    private Optional<ParameterDeviation> calculatePair(
            Long workId,
            int projectChannelIndex,
            List<MeasurementChannel> measurements,
            String parameter
    ) {
        var project = repository.findProjectChannel(
                workId,
                projectChannelIndex
        ).orElse(null);

        if (project == null) {
            log.warn(
                    "Project channel metadata is missing: workId={}, channel={}",
                    workId,
                    projectChannelIndex
            );
            return Optional.empty();
        }

        if (project.physicalTypeId() != MILLIMETERS) {
            log.warn(
                    "Unsupported project unit: workId={}, channel={}",
                    workId,
                    projectChannelIndex
            );
            return Optional.empty();
        }

        var recordedProjects = repository.findRecordedProjectChannels(
                workId,
                projectChannelIndex
        );

        double[] expected = null;

        double sumSquaredErrors = 0.0;
        long totalSamples = 0;

        for (var measurement : measurements) {

            if (!hasData(measurement)
                    || measurement.stepCount() <= 0
                    || measurement.scale() == null
                    || !Objects.equals(
                    measurement.physicalTypeId(), MILLIMETERS
            )) {

                log.warn(
                        "Measurement channel unavailable: workId={}, fragment={}, channel={}",
                        workId,
                        measurement.fragmentIndex(),
                        measurement.channelIndex()
                );
                continue;
            }

            double[] actual = ChannelDecoder.decode(
                    measurement.data(),
                    SIGNED_SHORT,
                    measurement.scale(),
                    measurement.stepCount()
            );

            byte[] recordedProject = recordedProjects.get(
                    measurement.fragmentId()
            );

            double[] alignedExpected;
            String projectSource;

            if (hasRecordedProject(recordedProject)) {

                alignedExpected = ChannelDecoder.decode(
                        recordedProject,
                        SIGNED_SHORT,
                        project.scale(),
                        measurement.stepCount()
                );

                projectSource = "CRM";

            } else {

                if (project.data() == null
                        || project.data().length == 0) {

                    log.warn(
                            "No project data: workId={}, fragment={}",
                            workId,
                            measurement.fragmentIndex()
                    );
                    continue;
                }

                if (project.againstPicketage() == null
                        || !Objects.equals(
                        project.againstPicketage(),
                        measurement.againstPicketage()
                )) {

                    log.warn(
                            "Unconfirmed direction compatibility: workId={}, fragment={}",
                            workId,
                            measurement.fragmentIndex()
                    );
                    continue;
                }

                if (expected == null) {
                    expected = ChannelDecoder.decode(
                            project.data(),
                            project.valueType(),
                            project.scale(),
                            project.stepCount()
                    );
                }

                alignedExpected = ChannelAligner.align(
                        expected,
                        project.stepSizeMm(),
                        measurement.stepSizeMm(),
                        measurement.startPosStepTenths(),
                        actual.length
                );

                projectSource = "PRM";
            }

            double rms = RmsCalculator.calculate(
                    alignedExpected,
                    actual
            );

            sumSquaredErrors += rms * rms * actual.length;
            totalSamples += actual.length;

            log.info(
                    "Fragment RMS: workId={}, fragment={}, parameter={}, projectSource={}, crmChannel={}, samples={}, rmsMm={}",
                    workId,
                    measurement.fragmentIndex(),
                    parameter,
                    projectSource,
                    measurement.channelIndex(),
                    actual.length,
                    rms
            );
        }

        if (totalSamples == 0) {
            log.warn(
                    "No comparable measurements: workId={}, parameter={}",
                    workId,
                    parameter
            );
            return Optional.empty();
        }

        double totalRms = Math.sqrt(
                sumSquaredErrors / totalSamples
        );

        log.info(
                "Work RMS: workId={}, parameter={}, samples={}, rmsMm={}",
                workId,
                parameter,
                totalSamples,
                totalRms
        );
        return Optional.of(new ParameterDeviation(sumSquaredErrors, totalSamples));
    }

    private List<MeasurementChannel> findLevelMeasurements(Long workId) {
        var rearLevels = repository.findMeasurementChannels(workId, 3);
        var workingLevels = repository.findMeasurementChannels(workId, 2);

        Map<Long, MeasurementChannel> workingByFragment = new HashMap<>();

        for (var measurement : workingLevels) {
            workingByFragment.put(
                    measurement.fragmentId(),
                    measurement
            );
        }

        List<MeasurementChannel> result = new ArrayList<>();

        for (var rear : rearLevels) {
            if (hasData(rear)) {
                result.add(rear);
            } else {
                var working = workingByFragment.get(
                        rear.fragmentId()
                );

                if (hasData(working)) {
                    result.add(working);
                }
            }
        }

        return result;
    }

    private boolean hasData(MeasurementChannel measurement) {
        return measurement != null
                && measurement.data() != null
                && measurement.data().length > 0;
    }

    private boolean hasRecordedProject(byte[] data) {
        if (data == null || data.length == 0) {
            return false;
        }

        for (byte value : data) {
            if (value != 0) {
                return true;
            }
        }

        return false;
    }
    public record ParameterDeviation(
            double sumSquaredErrors,
            long samples
    ) {
        public double rmsMm() {
            return Math.sqrt(sumSquaredErrors / samples);
        }
    }

    public record WorkDeviation(
            Optional<ParameterDeviation> alignment,
            Optional<ParameterDeviation> level
    ) {}
}