/*
 * This file is part of simrail-tools-backend, licensed under the MIT License (MIT).
 *
 * Copyright (c) 2024-present Pasqual Koschmieder and contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

CREATE TABLE server
(
  id               UUID        NOT NULL PRIMARY KEY,
  foreign_id       VARCHAR(24) NOT NULL UNIQUE,
  code             TEXT        NOT NULL,
  region           TEXT        NOT NULL,
  utc_offset_hours SMALLINT    NOT NULL,
  language         TEXT,
  scenery          TEXT        NOT NULL,
  tags             JSONB       NOT NULL,
  deleted          BOOLEAN     NOT NULL,
  registered_since TIMESTAMPTZ NOT NULL,
  updated_at       TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_server_code ON server (code);

CREATE TABLE dispatch_post
(
  id               UUID             NOT NULL PRIMARY KEY,
  server_id        UUID             NOT NULL REFERENCES server (id),
  foreign_id       VARCHAR(24)      NOT NULL,
  point_id         UUID             NOT NULL,
  name             TEXT             NOT NULL,
  difficulty_level SMALLINT         NOT NULL,
  pos_latitude     DOUBLE PRECISION NOT NULL,
  pos_longitude    DOUBLE PRECISION NOT NULL,
  image_urls       JSONB            NOT NULL,
  deleted          BOOLEAN          NOT NULL,
  registered_since TIMESTAMPTZ      NOT NULL,
  updated_at       TIMESTAMPTZ      NOT NULL,
  CONSTRAINT uk_dispatch_post_server_foreign UNIQUE (server_id, foreign_id)
);
CREATE INDEX idx_dispatch_post_server_point ON dispatch_post (server_id, point_id);

CREATE TABLE journey
(
  id                  UUID        NOT NULL PRIMARY KEY,
  server_id           UUID        NOT NULL REFERENCES server (id),
  foreign_run_id      UUID        NOT NULL UNIQUE,
  created_day         DATE        NOT NULL,
  first_event_time    TIMESTAMP   NOT NULL,
  last_event_time     TIMESTAMP   NOT NULL,
  first_playable_time TIMESTAMP,
  timetable_hash      BIGINT      NOT NULL,
  first_seen_time     TIMESTAMPTZ,
  last_seen_time      TIMESTAMPTZ,
  cancelled           BOOLEAN     NOT NULL DEFAULT FALSE,
  updated_at          TIMESTAMPTZ NOT NULL
)
-- [jooq ignore start]
WITH (fillfactor = 85)
-- [jooq ignore stop]
;

CREATE INDEX idx_journey_created_day ON journey (created_day);
-- [jooq ignore start]
CREATE INDEX idx_journey_cancel_candidates ON journey (server_id, first_playable_time) WHERE first_seen_time IS NULL AND cancelled = FALSE;
-- [jooq ignore stop]

CREATE TABLE journey_transport
(
  journey_id        UUID      NOT NULL,
  segment_index     SMALLINT  NOT NULL,
  created_day       DATE      NOT NULL,
  server_id         UUID      NOT NULL,
  category          TEXT      NOT NULL,
  category_external TEXT,
  number            TEXT      NOT NULL,
  type              TEXT      NOT NULL,
  line              TEXT,
  label             TEXT,
  first_event_time  TIMESTAMP NOT NULL,
  last_event_time   TIMESTAMP NOT NULL,
  PRIMARY KEY (journey_id, segment_index)
);
CREATE INDEX idx_journey_transport_number ON journey_transport (server_id, number, first_event_time);
CREATE INDEX idx_journey_transport_created_day ON journey_transport (created_day);
-- [jooq ignore start]
CREATE INDEX idx_journey_transport_line ON journey_transport (server_id, line, first_event_time) WHERE line IS NOT NULL;
-- [jooq ignore stop]

CREATE TABLE journey_event
(
  journey_id         UUID      NOT NULL,
  event_index        SMALLINT  NOT NULL,
  created_day        DATE      NOT NULL,
  server_id          UUID      NOT NULL,
  point_id           UUID      NOT NULL,
  event_type         TEXT      NOT NULL,
  scheduled_time     TIMESTAMP NOT NULL,
  stop_type          TEXT      NOT NULL,
  scheduled_track    SMALLINT,
  scheduled_platform SMALLINT,
  segment_index      SMALLINT  NOT NULL,
  max_speed          SMALLINT  NOT NULL,
  in_playable_border BOOLEAN   NOT NULL,
  enters_playable    BOOLEAN   NOT NULL,
  additional         BOOLEAN   NOT NULL,
  PRIMARY KEY (journey_id, event_index, created_day)
)
-- [jooq ignore start]
PARTITION BY RANGE (created_day)
-- [jooq ignore stop]
;

CREATE INDEX idx_journey_event_board ON journey_event (point_id, server_id, event_type, scheduled_time);
-- [jooq ignore start]
CREATE INDEX idx_journey_event_playable_entry ON journey_event (server_id, scheduled_time) WHERE enters_playable;
-- [jooq ignore stop]

CREATE TABLE journey_event_actual
(
  journey_id        UUID      NOT NULL,
  event_index       SMALLINT  NOT NULL,
  created_day       DATE      NOT NULL,
  server_id         UUID      NOT NULL,
  point_id          UUID      NOT NULL,
  event_type        TEXT      NOT NULL,
  actual_time       TIMESTAMP NOT NULL,
  realtime_track    SMALLINT,
  realtime_platform SMALLINT,
  PRIMARY KEY (journey_id, event_index, created_day)
)
-- [jooq ignore start]
PARTITION BY RANGE (created_day)
-- [jooq ignore stop]
;

CREATE INDEX idx_journey_event_actual_board ON journey_event_actual (point_id, server_id, event_type, actual_time);

CREATE TABLE journey_vehicle_sequence
(
  journey_id  UUID        NOT NULL PRIMARY KEY,
  created_day DATE        NOT NULL,
  resolve_key TEXT        NOT NULL,
  status      TEXT        NOT NULL,
  vehicles    JSONB       NOT NULL,
  railcar_ids UUID ARRAY  NOT NULL,
  updated_at  TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_journey_vehicle_sequence_resolve_key ON journey_vehicle_sequence (resolve_key);
CREATE INDEX idx_journey_vehicle_sequence_created_day ON journey_vehicle_sequence (created_day);
-- [jooq ignore start]
CREATE INDEX idx_journey_vehicle_sequence_railcars ON journey_vehicle_sequence USING gin (railcar_ids);
-- [jooq ignore stop]
