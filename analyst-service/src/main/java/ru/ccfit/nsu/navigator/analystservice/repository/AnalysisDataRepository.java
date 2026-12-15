package ru.ccfit.nsu.navigator.analystservice.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class AnalysisDataRepository {

    private final JdbcTemplate jdbcTemplate;

    public AnalysisDataRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<ProjectChannel> findProjectChannel(Long workId, int channelIndex) {
        String sql = """
                SELECT
                    cc.channel_index,
                    cc.value_type,
                    cc.physical_type_id,
                    cc.scale,
                    cc.data,
                    w.step_size_mm,
                    w.step_count,
                    c.against_picketage
                FROM calculation_channel cc
                JOIN calculation c ON c.work_id = cc.work_id
                JOIN works w ON w.id = cc.work_id
                WHERE cc.work_id = ?
                  AND cc.channel_index = ?
                """;

        return jdbcTemplate.query(sql,
                (rs, rowNum) -> new ProjectChannel(
                        rs.getInt("channel_index"),
                        rs.getInt("value_type"),
                        rs.getInt("physical_type_id"),
                        rs.getFloat("scale"),
                        rs.getBytes("data"),
                        rs.getInt("step_size_mm"),
                        rs.getLong("step_count"),
                        rs.getObject("against_picketage", Boolean.class)
                ),
                workId,
                channelIndex
        ).stream().findFirst();
    }

    public List<MeasurementChannel> findMeasurementChannels(
            Long workId,
            int channelIndex
    ) {
        if (channelIndex < 0 || channelIndex > 7) {
            throw new IllegalArgumentException(
                    "Invalid measurement channel: " + channelIndex
            );
        }

        String sql = """
                SELECT
                    cf.id AS fragment_id,
                    cf.fragment_index,
                    cf.start_pos_step_tenths,
                    cf.end_pos_step_tenths,
                    cf.step_size_mm,
                    cf.step_count,
                    cf.against_picketage,
                    cfc.data,
                    sc.physical_type_id,
                    sc.scale
                FROM correction_fragment cf
                LEFT JOIN correction_fragment_channel cfc
                    ON cfc.fragment_id = cf.id
                    AND cfc.channel_index = ?
                LEFT JOIN survey_channel sc
                    ON sc.work_id = cf.work_id
                    AND sc.channel_index = cfc.channel_index
                WHERE cf.work_id = ?
                ORDER BY cf.fragment_index
                """;

        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new MeasurementChannel(
                        rs.getLong("fragment_id"),
                        rs.getInt("fragment_index"),
                        rs.getInt("start_pos_step_tenths"),
                        rs.getInt("end_pos_step_tenths"),
                        rs.getInt("step_size_mm"),
                        rs.getLong("step_count"),
                        rs.getObject("against_picketage", Boolean.class),
                        channelIndex,
                        rs.getObject("physical_type_id", Integer.class),
                        rs.getObject("scale", Float.class),
                        rs.getBytes("data")
                ),
                channelIndex,
                workId
        );
    }

    public record ProjectChannel(
            int channelIndex,
            int valueType,
            int physicalTypeId,
            float scale,
            byte[] data,
            int stepSizeMm,
            long stepCount,
            Boolean againstPicketage
    ) {
    }

    public record MeasurementChannel(
            long fragmentId,
            int fragmentIndex,
            int startPosStepTenths,
            int endPosStepTenths,
            int stepSizeMm,
            long stepCount,
            Boolean againstPicketage,
            int channelIndex,
            Integer physicalTypeId,
            Float scale,
            byte[] data
    ) {
    }
}