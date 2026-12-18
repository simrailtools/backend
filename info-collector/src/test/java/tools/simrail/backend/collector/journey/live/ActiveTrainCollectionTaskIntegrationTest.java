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

package tools.simrail.backend.collector.journey.live;

import io.nats.client.Connection;
import io.nats.client.Subscription;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import tools.simrail.backend.collector.journey.timetable.TimetableIngestionTask;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.collector.support.CollectorIntegrationTest;
import tools.simrail.backend.collector.support.SimRailStubs;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.event.EventSubjectFactory;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyIds;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.proto.EventBusProto;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.records.JourneyEventActualRecord;
import tools.simrail.backend.database.generated.jooq.tables.records.JourneyEventRecord;

class ActiveTrainCollectionTaskIntegrationTest extends CollectorIntegrationTest {

  private static final UUID RUN_ID = UUID.fromString("02c47da8-726d-4dba-a3a7-de434446b291");
  private static final UUID KRAKOW_ID = UUID.fromString("44af7a07-1f5b-4700-b140-576d9d48e0ef");
  private static final UUID SOSNOWIEC_ID = UUID.fromString("a50dcebe-76b0-43d4-840e-6a8475c9756d");
  private static final UUID KATOWICE_ID = UUID.fromString("9474d33a-1f42-4e1e-8bf8-84258e4e3dfa");

  // a train that is not part of the timetable, it keeps the list of active trains non-empty
  private static final SimRailStubs.TestTrain OTHER_TRAIN =
    new SimRailStubs.TestTrain("train-2", UUID.randomUUID(), 48.5, 15.5, null, List.of());
  private static final SimRailStubs.TestTrain TRAIN =
    new SimRailStubs.TestTrain("train-1", RUN_ID, 0, 0, null, List.of());

  @Autowired
  private ActiveTrainCollectionTask trainCollectionTask;
  @Autowired
  private TimetableIngestionTask ingestionTask;
  @Autowired
  @Qualifier("journey_realtime_cache")
  private DataCache<EventBusProto.JourneyUpdateFrame> journeyCache;

  private UUID journeyId;
  private SimRailServerDescriptor server;
  private Connection eventBus;

  @BeforeEach
  void setUp() throws Exception {
    this.server = this.createServer();
    this.journeyId = JourneyIds.journeyId(this.server.id(), RUN_ID);
    this.eventBus = this.openEventBusConnection();

    SimRailStubs.stubTimetable(this.simrailMock, SimRailStubs.readResource("fixtures/timetable.json"));
    this.ingestionTask.ingestForServer(this.server);
  }

  @AfterEach
  void closeEventBus() throws InterruptedException {
    this.eventBus.close();
  }

  @Test
  void recordsTheRealtimeFactsOfAJourney() throws Exception {
    var updates = this.subscribe(EventSubjectFactory.createJourneyUpdateSubjectV1(
      this.server.id().toString(),
      this.journeyId.toString()));
    var removals = this.subscribe(EventSubjectFactory.createJourneyRemoveSubjectV1(
      this.server.id().toString(),
      this.journeyId.toString()));
    var start = LocalDateTime.now(ZoneOffset.UTC);

    // spawn in Kraków Główny: arrival at the planned point
    this.collect(TRAIN.at(50.06880396545, 19.9468953186, null));
    var journey = this.dsl.selectFrom(Tables.JOURNEY).fetchSingle();
    Assertions.assertThat(journey.getFirstSeenTime()).isNotNull();
    Assertions.assertThat(journey.getLastSeenTime()).isNull();
    Assertions.assertThat(this.fetchActuals()).singleElement().satisfies(actual -> {
      Assertions.assertThat(actual.getEventIndex()).isEqualTo(300);
      Assertions.assertThat(actual.getPointId()).isEqualTo(KRAKOW_ID);
      Assertions.assertThat(actual.getEventType()).isEqualTo(JourneyEventType.ARRIVAL);
      Assertions.assertThat(actual.getCreatedDay()).isEqualTo(journey.getCreatedDay());
      Assertions.assertThat(actual.getActualTime()).isBetween(start, LocalDateTime.now(ZoneOffset.UTC));
      Assertions.assertThat(actual.getRealtimeTrack()).isNull();
    });
    var updateFrame = EventBusProto.JourneyUpdateFrame.parseFrom(updates.nextMessage(Duration.ofSeconds(5)).getData());
    Assertions.assertThat(updateFrame.getIds().getForeignId()).isEqualTo(RUN_ID.toString());
    Assertions.assertThat(updateFrame.getJourneyData().getCurrentPointId()).isEqualTo(KRAKOW_ID.toString());
    Assertions.assertThat(this.journeyCache.findByPrimaryKey(this.journeyId.toString())).isEqualTo(updateFrame);

    // drive through Sosnowiec Główny, which is not planned: departure from Kraków and just-in-time arrival
    this.collect(TRAIN.at(50.27960559085, 19.12769641805, null));
    var jitEvents = this.dsl.selectFrom(Tables.JOURNEY_EVENT)
      .where(Tables.JOURNEY_EVENT.ADDITIONAL.isTrue())
      .orderBy(Tables.JOURNEY_EVENT.EVENT_INDEX)
      .fetch();
    Assertions.assertThat(jitEvents).hasSize(2).allSatisfy(event -> {
      Assertions.assertThat(event.getPointId()).isEqualTo(SOSNOWIEC_ID);
      Assertions.assertThat(event.getStopType()).isEqualTo(JourneyStopType.NONE);
      Assertions.assertThat(event.getMaxSpeed()).isEqualTo(100);
      Assertions.assertThat(event.getCreatedDay()).isEqualTo(journey.getCreatedDay());
    });
    Assertions.assertThat(jitEvents).extracting(JourneyEventRecord::getEventIndex).containsExactly(302, 303);
    Assertions.assertThat(this.fetchActuals())
      .extracting(JourneyEventActualRecord::getEventIndex)
      .containsExactly(300, 301, 302);

    // arrive in Katowice in front of signal KO_M1: track 1, platform 2
    this.collect(TRAIN.at(50.25714498085, 19.02138353195, "KO_M1"));
    var katowiceArrival = this.fetchActual(900);
    Assertions.assertThat(katowiceArrival.getPointId()).isEqualTo(KATOWICE_ID);
    Assertions.assertThat(katowiceArrival.getRealtimeTrack()).isEqualTo(1);
    Assertions.assertThat(katowiceArrival.getRealtimePlatform()).isEqualTo(2);
    Assertions.assertThat(this.fetchActuals())
      .extracting(JourneyEventActualRecord::getEventIndex)
      .containsExactly(300, 301, 302, 303, 900);

    // move to another platform within Katowice
    this.collect(TRAIN.at(50.25714498085, 19.02138353195, "KO_M2"));
    katowiceArrival = this.fetchActual(900);
    Assertions.assertThat(katowiceArrival.getRealtimeTrack()).isEqualTo(2);
    Assertions.assertThat(katowiceArrival.getRealtimePlatform()).isEqualTo(3);

    // leave Katowice: the departure keeps the platform where the train stopped
    this.collect(TRAIN.at(48.0, 15.0, null));
    var katowiceDeparture = this.fetchActual(901);
    Assertions.assertThat(katowiceDeparture.getEventType()).isEqualTo(JourneyEventType.DEPARTURE);
    Assertions.assertThat(katowiceDeparture.getRealtimeTrack()).isEqualTo(2);
    Assertions.assertThat(katowiceDeparture.getRealtimePlatform()).isEqualTo(3);

    // the train disappears from the server
    SimRailStubs.stubTrains(this.simrailMock, List.of(OTHER_TRAIN));
    this.trainCollectionTask.collectForServer(this.server);
    Assertions.assertThat(this.dsl.selectFrom(Tables.JOURNEY).fetchSingle().getLastSeenTime()).isNotNull();
    Assertions.assertThat(this.journeyCache.findByPrimaryKey(this.journeyId.toString())).isNull();
    var removeFrame = EventBusProto.JourneyRemoveFrame.parseFrom(removals.nextMessage(Duration.ofSeconds(5)).getData());
    Assertions.assertThat(removeFrame.getJourneyId()).isEqualTo(this.journeyId.toString());
  }

  @Test
  void publishesTrainsWithoutStoredJourneyWithoutRealtimeFacts() {
    var otherTrainInKrakow = OTHER_TRAIN.at(50.06880396545, 19.9468953186, null);
    SimRailStubs.stubTrains(this.simrailMock, List.of(otherTrainInKrakow));
    this.trainCollectionTask.collectForServer(this.server);

    Assertions.assertThat(this.dsl.fetchCount(Tables.JOURNEY_EVENT_ACTUAL)).isZero();
    var otherJourneyId = JourneyIds.journeyId(this.server.id(), OTHER_TRAIN.runId());
    Assertions.assertThat(this.journeyCache.findByPrimaryKey(otherJourneyId.toString())).isNotNull();
  }

  private void collect(SimRailStubs.TestTrain train) {
    SimRailStubs.stubTrains(this.simrailMock, List.of(train, OTHER_TRAIN));
    this.trainCollectionTask.collectForServer(this.server);
  }

  private Subscription subscribe(String subject) throws Exception {
    var subscription = this.eventBus.subscribe(subject);
    this.eventBus.flush(Duration.ofSeconds(5));
    return subscription;
  }

  private List<JourneyEventActualRecord> fetchActuals() {
    return this.dsl.selectFrom(Tables.JOURNEY_EVENT_ACTUAL).orderBy(Tables.JOURNEY_EVENT_ACTUAL.EVENT_INDEX).fetch();
  }

  private JourneyEventActualRecord fetchActual(int eventIndex) {
    return this.dsl.selectFrom(Tables.JOURNEY_EVENT_ACTUAL)
      .where(Tables.JOURNEY_EVENT_ACTUAL.EVENT_INDEX.eq(eventIndex))
      .fetchSingle();
  }
}
