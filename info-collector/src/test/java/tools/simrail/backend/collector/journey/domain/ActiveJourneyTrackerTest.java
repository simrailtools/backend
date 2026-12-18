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

package tools.simrail.backend.collector.journey.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.simrail.backend.collector.support.CollectorIntegrationTest;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.point.SimRailPoint;
import tools.simrail.backend.common.point.SimRailPointProvider;

class ActiveJourneyTrackerTest extends CollectorIntegrationTest {

  private static final LocalDateTime SERVER_TIME = LocalDateTime.parse("2026-06-05T10:15:40");

  @Autowired
  private ActiveJourneyTracker tracker;
  @Autowired
  private SimRailPointProvider pointProvider;

  private static JourneyPlanEvent departure(int eventIndex, SimRailPoint point) {
    return event(eventIndex, point, JourneyEventType.DEPARTURE, JourneyStopType.NONE, null, null);
  }

  private static JourneyPlanEvent passengerDeparture(int eventIndex, SimRailPoint point) {
    return event(eventIndex, point, JourneyEventType.DEPARTURE, JourneyStopType.PASSENGER, 4, 3);
  }

  private static JourneyPlanEvent arrival(int eventIndex, SimRailPoint point) {
    return event(eventIndex, point, JourneyEventType.ARRIVAL, JourneyStopType.NONE, null, null);
  }

  private static JourneyPlanEvent event(
    int eventIndex,
    SimRailPoint point,
    JourneyEventType eventType,
    JourneyStopType stopType,
    Integer track,
    Integer platform
  ) {
    var time = LocalDateTime.parse("2026-06-05T10:00").plusMinutes(eventIndex);
    return new JourneyPlanEvent(
      eventIndex,
      point.id(),
      eventType,
      time,
      stopType,
      track,
      platform,
      0,
      120,
      true,
      false,
      false);
  }

  @Test
  void untrackedJourneyHasNoUpdates() {
    var change = new PointChange(null, this.point("Katowice"), null, SERVER_TIME);
    Assertions.assertThat(this.tracker.handlePointChange(UUID.randomUUID(), change)).isEmpty();
  }

  @Test
  void stopInfoAtTheFirstPointIsWrittenWithTheDeparture() {
    var katowice = this.point("Katowice");
    var journeyId = this.track(Set.of(), passengerDeparture(0, katowice), arrival(100, this.point("Kraków Główny")));

    var spawn = new PointChange(null, katowice, "KO_M1", SERVER_TIME);
    Assertions.assertThat(this.tracker.handlePointChange(journeyId, spawn)).isEmpty();

    var departure = new PointChange(katowice.id(), null, null, SERVER_TIME);
    var update = this.tracker.handlePointChange(journeyId, departure).orElseThrow();
    Assertions.assertThat(update.addedEvents()).isEmpty();
    Assertions.assertThat(update.confirmedEvents()).singleElement().satisfies(confirmed -> {
      Assertions.assertThat(confirmed.event().eventIndex()).isZero();
      Assertions.assertThat(confirmed.actualTime()).isEqualTo(SERVER_TIME);
      Assertions.assertThat(confirmed.stopInfo()).isEqualTo(new PassengerStopInfo(1, 2));
    });
  }

  @Test
  void unplannedPointAddsJustInTimeEvents() {
    var sosnowiec = this.point("Sosnowiec Główny");
    var journeyId = this.track(
      Set.of(0),
      departure(0, this.point("Katowice")),
      arrival(100, this.point("Kraków Główny")));

    var update = this.tracker
      .handlePointChange(journeyId, new PointChange(null, sosnowiec, null, SERVER_TIME))
      .orElseThrow();
    Assertions.assertThat(update.addedEvents())
      .extracting(JourneyPlanEvent::eventIndex, JourneyPlanEvent::eventType, JourneyPlanEvent::scheduledTime)
      .containsExactly(
        Assertions.tuple(1, JourneyEventType.ARRIVAL, LocalDateTime.parse("2026-06-05T10:16")),
        Assertions.tuple(2, JourneyEventType.DEPARTURE, LocalDateTime.parse("2026-06-05T10:16")));
    Assertions.assertThat(update.addedEvents()).allSatisfy(event -> {
      Assertions.assertThat(event.pointId()).isEqualTo(sosnowiec.id());
      Assertions.assertThat(event.additional()).isTrue();
    });
    Assertions.assertThat(update.confirmedEvents())
      .extracting(confirmed -> confirmed.event().eventIndex())
      .containsExactly(1);

    var departure = this.tracker
      .handlePointChange(journeyId, new PointChange(sosnowiec.id(), null, null, SERVER_TIME))
      .orElseThrow();
    Assertions.assertThat(departure.confirmedEvents())
      .extracting(confirmed -> confirmed.event().eventIndex())
      .containsExactly(2);
  }

  @Test
  void returningToThePointOfTheLastDepartureAddsNoEvents() {
    var katowice = this.point("Katowice");
    var journeyId = this.track(Set.of(0), departure(0, katowice), arrival(100, this.point("Kraków Główny")));
    Assertions
      .assertThat(this.tracker.handlePointChange(journeyId, new PointChange(null, katowice, null, SERVER_TIME)))
      .isEmpty();
  }

  @Test
  void confirmedEventsAreNotConfirmedAgain() {
    var krakow = this.point("Kraków Główny");
    var journeyId = this.track(Set.of(), departure(0, this.point("Katowice")), arrival(100, krakow));
    var arrival = new PointChange(null, krakow, null, SERVER_TIME);
    Assertions.assertThat(this.tracker.handlePointChange(journeyId, arrival)).isPresent();
    Assertions.assertThat(this.tracker.handlePointChange(journeyId, arrival)).isEmpty();
  }

  private UUID track(Set<Integer> confirmedEventIndices, JourneyPlanEvent... events) {
    var journeyId = UUID.randomUUID();
    var snapshot = new ActiveJourneySnapshot(
      journeyId,
      UUID.randomUUID(),
      LocalDate.now(),
      List.of(events),
      confirmedEventIndices);
    this.tracker.track(snapshot);
    return journeyId;
  }

  private SimRailPoint point(String name) {
    return this.pointProvider.findPointByName(name).orElseThrow();
  }
}
