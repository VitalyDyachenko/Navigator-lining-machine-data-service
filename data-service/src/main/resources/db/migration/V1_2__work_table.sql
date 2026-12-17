CREATE TABLE works
(
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    machine_name VARCHAR(24) NOT NULL,
    machine_number BIGINT NOT NULL,
    peregon_id BIGINT NOT NULL REFERENCES peregon (id),
    main_track_id BIGINT NOT NULL REFERENCES main_track (id),

    track_number VARCHAR(7),
    adm_code SMALLINT,

    step_size_mm INTEGER NOT NULL,
    step_count BIGINT NOT NULL,

    upload_time TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    status VARCHAR(16) NOT NULL DEFAULT 'analyzing',
    mark NUMERIC(12, 4),
    alignment_rms_mm NUMERIC(12, 4),
    level_rms_mm NUMERIC(12, 4),
    status_description TEXT,

    FOREIGN KEY (machine_name, machine_number)
        REFERENCES machine (name, number),

    CONSTRAINT chk_works_status
        CHECK (status IN ('analyzing', 'done', 'error')),

    CONSTRAINT chk_works_rms_range
        CHECK (
            (alignment_rms_mm IS NULL OR alignment_rms_mm >= 0)
                AND
            (level_rms_mm IS NULL OR level_rms_mm >= 0)
            ),

    CONSTRAINT chk_works_mark_consistency
        CHECK (
            mark IS NOT DISTINCT FROM
            GREATEST(alignment_rms_mm, level_rms_mm)
),

CONSTRAINT chk_works_mark_by_status
    CHECK (
        (status = 'done' AND mark IS NOT NULL)
        OR
        (status <> 'done' AND mark IS NULL)
    ),
    CONSTRAINT chk_works_status_description_by_status
        CHECK (
            (status = 'error' AND status_description IS NOT NULL)
                OR (status <> 'error' AND status_description IS NULL)
            )
);
CREATE INDEX idx_works_status ON works (status);
CREATE INDEX idx_works_machine ON works (machine_name, machine_number);

CREATE TABLE work_files
(
    id BIGINT PRIMARY KEY REFERENCES works(id),

    filename      VARCHAR(255) NOT NULL,

    survey_file          BYTEA        NOT NULL,
    calculation_file     BYTEA        NOT NULL,
    work_file            BYTEA        NOT NULL
);

CREATE TABLE station_position
(
    work_id BIGINT NOT NULL REFERENCES works(id),

    station_order SMALLINT NOT NULL CHECK (station_order IN (1, 2)),

    station_id BIGINT NOT NULL REFERENCES station(id),

    --Исходный OS_PRIZ_ID — признак оси раздельного пункта
    axis_attribute_id SMALLINT,

    axis_km INTEGER,
    axis_m SMALLINT,

    start_km INTEGER,
    start_m SMALLINT,

    end_km INTEGER,
    end_m SMALLINT,

    PRIMARY KEY (work_id, station_order)
);

CREATE TABLE geo_coord
(
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    work_id BIGINT NOT NULL REFERENCES works(id),
    is_project BOOLEAN NOT NULL, -- true - prm, false - srv
    point_index INTEGER NOT NULL,

    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    altitude DOUBLE PRECISION NOT NULL,

    CONSTRAINT uq_geo_point UNIQUE (work_id, is_project, point_index)
);