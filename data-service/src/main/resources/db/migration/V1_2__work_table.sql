CREATE TABLE works
(
    --TODO CHANGES BECAUSE WE NEED A PARSER FOR THAT
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    machine_id BIGINT NOT NULL REFERENCES machine (id),
    peregon_id BIGINT NOT NULL REFERENCES peregon (id),
    main_track_id BIGINT NOT NULL REFERENCES main_track (id),

    track_number VARCHAR(7),
    adm_code SMALLINT,

    step_size_mm INTEGER NOT NULL,
    step_count BIGINT NOT NULL,

    upload_time TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP, -- В какой момент работа была загружена в бд

    status VARCHAR(16) NOT NULL DEFAULT 'analyzing',
    mark NUMERIC(4, 2),
    status_description TEXT,

    CONSTRAINT chk_works_status
        CHECK (status IN ('analyzing', 'done', 'error')),

    CONSTRAINT chk_works_mark_range
        CHECK (mark IS NULL OR (mark >= 0.00 AND mark <= 10.00)),

    CONSTRAINT chk_works_mark_by_status
        CHECK (
            (status = 'done' AND mark IS NOT NULL)
                OR (status <> 'done' AND mark IS NULL)
            ),

    CONSTRAINT chk_works_status_description_by_status
        CHECK (
            (status = 'error' AND status_description IS NOT NULL)
                OR (status <> 'error' AND status_description IS NULL)
            )
);
CREATE INDEX idx_works_status ON works (status);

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