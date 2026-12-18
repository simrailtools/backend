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

package tools.simrail.backend.collector.journey.timetable;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.collector.support.CollectorIntegrationTest;
import tools.simrail.backend.collector.support.SimRailStubs;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyIds;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.journey.JourneyTransportType;
import tools.simrail.backend.common.vehicle.JourneyVehicle;
import tools.simrail.backend.common.vehicle.JourneyVehicleStatus;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.records.JourneyEventRecord;

class TimetableIngestionIntegrationTest extends CollectorIntegrationTest {

  private static final UUID RUN_ID = UUID.fromString("02c47da8-726d-4dba-a3a7-de434446b291");
  private static final UUID KATOWICE_ID = UUID.fromString("9474d33a-1f42-4e1e-8bf8-84258e4e3dfa");
  private static final UUID RAILCAR_ID = UUID.fromString("c45d7200-5d13-4ef6-8ae7-41af95f83880");
  private static final String TIMETABLE = SimRailStubs.readResource("fixtures/timetable.json");

  @Autowired
  private TimetableIngestionTask ingestionTask;

  private SimRailServerDescriptor server;
  private UUID journeyId;

  @BeforeEach
  void setUp() {
    this.server = this.createServer();
    this.journeyId = JourneyIds.journeyId(this.server.id(), RUN_ID);
  }

  @Test
  void ingestsThePlanOfATrainRun() {
    this.ingest(TIMETABLE);

    var journey = this.dsl.selectFrom(Tables.JOURNEY).fetchSingle();
    Assertions.assertThat(journey.getId()).isEqualTo(this.journeyId);
    Assertions.assertThat(journey.getServerId()).isEqualTo(this.server.id());
    Assertions.assertThat(journey.getForeignRunId()).isEqualTo(RUN_ID);
    Assertions.assertThat(journey.getCreatedDay()).isEqualTo(LocalDate.now(ZoneOffset.UTC));
    Assertions.assertThat(journey.getFirstEventTime()).isEqualTo(LocalDateTime.parse("2026-12-19T02:21"));
    Assertions.assertThat(journey.getLastEventTime()).isEqualTo(LocalDateTime.parse("2026-12-19T07:00"));
    Assertions.assertThat(journey.getFirstPlayableTime()).isEqualTo(LocalDateTime.parse("2026-12-19T05:04"));
    Assertions.assertThat(journey.getFirstSeenTime()).isNull();
    Assertions.assertThat(journey.getCancelled()).isFalse();

    var transport = this.dsl.selectFrom(Tables.JOURNEY_TRANSPORT).fetchSingle();
    Assertions.assertThat(transport.getJourneyId()).isEqualTo(this.journeyId);
    Assertions.assertThat(transport.getSegmentIndex()).isZero();
    Assertions.assertThat(transport.getCategory()).isEqualTo("EIE");
    Assertions.assertThat(transport.getCategoryExternal()).isEqualTo("EIC");
    Assertions.assertThat(transport.getNumber()).isEqualTo("3601");
    Assertions.assertThat(transport.getType()).isEqualTo(JourneyTransportType.NATIONAL_EXPRESS_TRAIN);
    Assertions.assertThat(transport.getLine()).isNull();
    Assertions.assertThat(transport.getFirstEventTime()).isEqualTo(LocalDateTime.parse("2026-12-19T02:21"));
    Assertions.assertThat(transport.getLastEventTime()).isEqualTo(LocalDateTime.parse("2026-12-19T07:00"));

    var events = this.dsl.selectFrom(Tables.JOURNEY_EVENT).orderBy(Tables.JOURNEY_EVENT.EVENT_INDEX).fetch();
    Assertions.assertThat(events)
      .extracting(
        JourneyEventRecord::getEventIndex,
        JourneyEventRecord::getEventType,
        JourneyEventRecord::getInPlayableBorder,
        JourneyEventRecord::getEntersPlayable)
      .containsExactly(
        Assertions.tuple(0, JourneyEventType.DEPARTURE, false, false),
        Assertions.tuple(100, JourneyEventType.ARRIVAL, false, false),
        Assertions.tuple(101, JourneyEventType.DEPARTURE, false, false),
        Assertions.tuple(300, JourneyEventType.ARRIVAL, false, false),
        Assertions.tuple(301, JourneyEventType.DEPARTURE, false, false),
        Assertions.tuple(500, JourneyEventType.ARRIVAL, true, true),
        Assertions.tuple(501, JourneyEventType.DEPARTURE, true, false),
        Assertions.tuple(700, JourneyEventType.ARRIVAL, true, false),
        Assertions.tuple(701, JourneyEventType.DEPARTURE, true, false),
        Assertions.tuple(900, JourneyEventType.ARRIVAL, true, false),
        Assertions.tuple(901, JourneyEventType.DEPARTURE, true, false),
        Assertions.tuple(1100, JourneyEventType.ARRIVAL, false, false),
        Assertions.tuple(1101, JourneyEventType.DEPARTURE, false, false),
        Assertions.tuple(1300, JourneyEventType.ARRIVAL, false, false),
        Assertions.tuple(1301, JourneyEventType.DEPARTURE, false, false),
        Assertions.tuple(1500, JourneyEventType.ARRIVAL, false, false),
        Assertions.tuple(1501, JourneyEventType.DEPARTURE, false, false),
        Assertions.tuple(1700, JourneyEventType.ARRIVAL, false, false));
    Assertions.assertThat(events).allSatisfy(event -> {
      Assertions.assertThat(event.getJourneyId()).isEqualTo(this.journeyId);
      Assertions.assertThat(event.getCreatedDay()).isEqualTo(journey.getCreatedDay());
      Assertions.assertThat(event.getServerId()).isEqualTo(this.server.id());
      Assertions.assertThat(event.getSegmentIndex()).isZero();
      Assertions.assertThat(event.getAdditional()).isFalse();
    });

    // Katowice: passenger stop with track 4 and platform III
    var katowiceArrival = events.get(9);
    Assertions.assertThat(katowiceArrival.getPointId()).isEqualTo(KATOWICE_ID);
    Assertions.assertThat(katowiceArrival.getScheduledTime()).isEqualTo(LocalDateTime.parse("2026-12-19T05:14"));
    Assertions.assertThat(katowiceArrival.getStopType()).isEqualTo(JourneyStopType.PASSENGER);
    Assertions.assertThat(katowiceArrival.getScheduledTrack()).isEqualTo(4);
    Assertions.assertThat(katowiceArrival.getScheduledPlatform()).isEqualTo(3);
    Assertions.assertThat(katowiceArrival.getMaxSpeed()).isEqualTo(70);
    Assertions.assertThat(events.get(10).getScheduledTime()).isEqualTo(LocalDateTime.parse("2026-12-19T05:17"));

    // Katowice Zawodzie: drive-through without stop
    Assertions.assertThat(events.get(7).getStopType()).isEqualTo(JourneyStopType.NONE);
    Assertions.assertThat(events.get(7).getScheduledTrack()).isNull();
    Assertions.assertThat(events.get(7).getScheduledPlatform()).isNull();

    // no previous sequence of the train is known
    var sequence = this.dsl.selectFrom(Tables.JOURNEY_VEHICLE_SEQUENCE).fetchSingle();
    Assertions.assertThat(sequence.getJourneyId()).isEqualTo(this.journeyId);
    Assertions.assertThat(sequence.getStatus()).isEqualTo(JourneyVehicleStatus.UNKNOWN);
    Assertions.assertThat(sequence.getResolveKey()).isEqualTo(this.server.id() + "3601" + "2026-12-19T02:20");
    Assertions.assertThat(sequence.getVehicles()).isEmpty();
    Assertions.assertThat(sequence.getRailcarIds()).isEmpty();
  }

  @Test
  void unchangedTimetableIsNotWrittenAgain() {
    this.ingest(TIMETABLE);
    var firstUpdate = this.fetchJourneyUpdatedAt();

    this.ingest(TIMETABLE);

    Assertions.assertThat(this.fetchJourneyUpdatedAt()).isEqualTo(firstUpdate);
    Assertions.assertThat(this.dsl.fetchCount(Tables.JOURNEY_EVENT)).isEqualTo(18);
  }

  @Test
  void changedTimetableUpdatesTheEventsOfAnUnstartedJourney() {
    this.ingest(TIMETABLE);
    var createdDay = this.dsl.select(Tables.JOURNEY.CREATED_DAY).from(Tables.JOURNEY).fetchSingle().value1();
    var firstHash = this.fetchTimetableHash();

    // without the last point the journey ends at Opole (index 1500)
    this.ingest(TIMETABLE.replace("Wrocław Główny", "Unknown Point"));

    Assertions.assertThat(this.fetchTimetableHash()).isNotEqualTo(firstHash);
    var journey = this.dsl.selectFrom(Tables.JOURNEY).fetchSingle();
    Assertions.assertThat(journey.getCreatedDay()).isEqualTo(createdDay);
    Assertions.assertThat(journey.getLastEventTime()).isEqualTo(LocalDateTime.parse("2026-12-19T06:16"));
    Assertions.assertThat(this.dsl.select(Tables.JOURNEY_EVENT.EVENT_INDEX)
        .from(Tables.JOURNEY_EVENT)
        .orderBy(Tables.JOURNEY_EVENT.EVENT_INDEX.desc())
        .limit(2)
        .fetch(Tables.JOURNEY_EVENT.EVENT_INDEX))
      .containsExactly(1500, 1301);
    Assertions.assertThat(this.dsl.fetchCount(Tables.JOURNEY_EVENT)).isEqualTo(16);
    Assertions.assertThat(this.dsl.selectFrom(Tables.JOURNEY_TRANSPORT).fetchSingle().getLastEventTime())
      .isEqualTo(LocalDateTime.parse("2026-12-19T06:16"));
  }

  @Test
  void changedTimetableDoesNotUpdateAStartedJourney() {
    this.ingest(TIMETABLE);
    var firstHash = this.fetchTimetableHash();
    this.dsl.update(Tables.JOURNEY).set(Tables.JOURNEY.FIRST_SEEN_TIME, Instant.now()).execute();
    this.ingest(TIMETABLE.replace("Wrocław Główny", "Unknown Point"));

    Assertions.assertThat(this.fetchTimetableHash()).isEqualTo(firstHash);
    Assertions.assertThat(this.dsl.fetchCount(Tables.JOURNEY_EVENT)).isEqualTo(18);
  }

  @Test
  void predictsTheVehicleSequenceFromThePreviousDay() {
    var vehicles = List.of(new JourneyVehicle(0, RAILCAR_ID, null, null));
    this.dsl.insertInto(Tables.JOURNEY_VEHICLE_SEQUENCE)
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.JOURNEY_ID, UUID.randomUUID())
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.CREATED_DAY, LocalDate.now(ZoneOffset.UTC))
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.RESOLVE_KEY, this.server.id() + "3601" + "2026-12-18T02:20")
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.STATUS, JourneyVehicleStatus.REAL)
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.VEHICLES, vehicles)
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.RAILCAR_IDS, new UUID[]{RAILCAR_ID})
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.UPDATED_AT, Instant.now())
      .execute();
    this.ingest(TIMETABLE);

    var sequence = this.dsl.selectFrom(Tables.JOURNEY_VEHICLE_SEQUENCE)
      .where(Tables.JOURNEY_VEHICLE_SEQUENCE.JOURNEY_ID.eq(this.journeyId))
      .fetchSingle();
    Assertions.assertThat(sequence.getStatus()).isEqualTo(JourneyVehicleStatus.PREDICTION);
    Assertions.assertThat(sequence.getResolveKey()).isEqualTo(this.server.id() + "3601" + "2026-12-19T02:20");
    Assertions.assertThat(sequence.getVehicles()).isEqualTo(vehicles);
    Assertions.assertThat(sequence.getRailcarIds()).containsExactly(RAILCAR_ID);
  }

  private void ingest(String timetable) {
    SimRailStubs.stubTimetable(this.simrailMock, timetable);
    this.ingestionTask.ingestForServer(this.server);
  }

  private Instant fetchJourneyUpdatedAt() {
    return this.dsl.select(Tables.JOURNEY.UPDATED_AT).from(Tables.JOURNEY).fetchSingle().value1();
  }

  private long fetchTimetableHash() {
    return this.dsl.select(Tables.JOURNEY.TIMETABLE_HASH).from(Tables.JOURNEY).fetchSingle().value1();
  }
}
