package ru.ccfit.nsu.navigator.analystservice.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.ccfit.nsu.navigator.analystservice.analyzer.ChannelAligner;
import ru.ccfit.nsu.navigator.analystservice.analyzer.ChannelDecoder;
import ru.ccfit.nsu.navigator.analystservice.analyzer.RmsCalculator;
import ru.ccfit.nsu.navigator.analystservice.repository.AnalysisDataRepository;

import java.util.Objects;

@Service
public class WorkDeviationService {

    private static final Logger log = LoggerFactory.getLogger(WorkDeviationService.class);

    private static final int MILLIMETERS = 1;
    private static final int SIGNED_SHORT = 3;

    private final AnalysisDataRepository repository;

    public WorkDeviationService(AnalysisDataRepository repository) {
        this.repository = repository;
    }

    public void calculate(Long workId) {
        calculatePair(workId, 2, 1, "alignment");
        calculatePair(workId, 3, 3, "level");
    }

    private void calculatePair(
            Long workId,
            int projectChannelIndex,
            int measurementChannelIndex,
            String parameter
    ) {
        var project = repository.findProjectChannel(workId, projectChannelIndex).orElse(null);

        if (project == null || project.data() == null) {
            log.warn("Project channel is missing: workId={}, channel={}", workId, projectChannelIndex);
            return;
        }

        if (project.physicalTypeId() != MILLIMETERS) {
            log.warn("Unsupported project unit: workId={}, channel={}", workId, projectChannelIndex);
            return;
        }

        double[] expected = ChannelDecoder.decode(
                project.data(),
                project.valueType(),
                project.scale(),
                project.stepCount()
        );

        var measurements = repository.findMeasurementChannels(workId, measurementChannelIndex);

        double sumSquaredErrors = 0.0;
        long totalSamples = 0;

        for (var measurement : measurements) {

            if (measurement.data() == null
                    || measurement.stepCount() == 0
                    || measurement.scale() == null
                    || !Objects.equals(
                    measurement.physicalTypeId(), MILLIMETERS
            )) {

                log.warn(
                        "Measurement channel unavailable: workId={}, fragment={}, channel={}",
                        workId,
                        measurement.fragmentIndex(),
                        measurementChannelIndex
                );
                continue;
            }

            if (project.againstPicketage() == null
                    || !Objects.equals(project.againstPicketage(), measurement.againstPicketage())) {

                log.warn(
                        "Unconfirmed direction compatibility: workId={}, fragment={}",
                        workId,
                        measurement.fragmentIndex()
                );
                continue;
            }

            double[] actual = ChannelDecoder.decode(
                    measurement.data(),
                    SIGNED_SHORT,
                    measurement.scale(),
                    measurement.stepCount()
            );

            double[] alignedExpected = ChannelAligner.align(
                    expected,
                    project.stepSizeMm(),
                    measurement.stepSizeMm(),
                    measurement.startPosStepTenths(),
                    actual.length
            );

            double rms = RmsCalculator.calculate(alignedExpected, actual);

            sumSquaredErrors += rms * rms * actual.length;
            totalSamples += actual.length;

            log.info(
                    "Fragment RMS: workId={}, fragment={}, parameter={}, samples={}, rmsMm={}",
                    workId,
                    measurement.fragmentIndex(),
                    parameter,
                    actual.length,
                    rms
            );
        }

        if (totalSamples == 0) {
            log.warn("No comparable measurements: workId={}, parameter={}", workId, parameter);
            return;
        }

        double totalRms = Math.sqrt(sumSquaredErrors / totalSamples);

        log.info(
                "Work RMS: workId={}, parameter={}, prmChannel={}, crmChannel={}, samples={}, rmsMm={}",
                workId,
                parameter,
                projectChannelIndex,
                measurementChannelIndex,
                totalSamples,
                totalRms
        );
    }
}