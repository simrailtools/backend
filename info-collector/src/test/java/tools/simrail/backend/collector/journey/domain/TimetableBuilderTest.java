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

import java.time.LocalDateTime;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;
import tools.simrail.backend.collector.support.CollectorIntegrationTest;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.external.sraws.model.SimRailAwsTrainRun;

/**
 * Edge cases of the timetable builder. Uses the application context for the real point data.
 */
class TimetableBuilderTest extends CollectorIntegrationTest {

  private static final UUID SERVER_ID = UUID.randomUUID();

  @Autowired
  private JsonMapper jsonMapper;
  @Autowired
  private TimetableBuilder timetableBuilder;

  private static String entry(String point, String arrival, String departure, String stopType) {
    return timetableEntry(point, arrival, departure, stopType, null, null);
  }

  private static String passengerEntry(String point, String arrival, String departure, int track, String platform) {
    return timetableEntry(point, arrival, departure, "CommercialStop", track, platform);
  }

  private static String timetableEntry(
    String point,
    String arrival,
    String departure,
    String stopType,
    @Nullable Integer track,
    @Nullable String platform
  ) {
    return """
      {
        "nameOfPoint": "%s", "displayedTrainNumber": "12345", "trainType": "ROJ", "arrivalTime": "%s",
        "departureTime": "%s", "stopType": "%s", "track": %s, "platform": %s, "maxSpeed": 100, "mileage": 1.0,
        "line": 1
      }
      """.formatted(point, arrival, departure, stopType, track, platform == null ? "null" : '"' + platform + '"');
  }

  @Test
  void longStopWithoutPlannedStopIsATechnicalStop() {
    var plan = this.build(
      entry("Kraków Główny", "2026-06-05 10:00:00", "2026-06-05 10:00:00", "NoStopOver"),
      entry("Katowice", "2026-06-05 10:30:00", "2026-06-05 10:36:00", "NoStopOver"),
      entry("Katowice Zawodzie", "2026-06-05 10:40:00", "2026-06-05 10:40:00", "NoStopOver"));

    Assertions.assertThat(plan.events())
      .extracting(JourneyPlanEvent::eventIndex, JourneyPlanEvent::eventType, JourneyPlanEvent::stopType)
      .containsExactly(
        Assertions.tuple(0, JourneyEventType.DEPARTURE, JourneyStopType.NONE),
        Assertions.tuple(100, JourneyEventType.ARRIVAL, JourneyStopType.TECHNICAL),
        Assertions.tuple(101, JourneyEventType.DEPARTURE, JourneyStopType.TECHNICAL),
        Assertions.tuple(300, JourneyEventType.ARRIVAL, JourneyStopType.NONE));
  }

  @Test
  void passengerStopWithoutStopTimeGetsAMinimalStopTime() {
    var plan = this.build(
      entry("Kraków Główny", "2026-06-05 10:00:00", "2026-06-05 10:00:00", "NoStopOver"),
      passengerEntry("Katowice", "2026-06-05 10:30:00", "2026-06-05 10:30:00", 1, "II"),
      entry("Katowice Zawodzie", "2026-06-05 10:40:00", "2026-06-05 10:40:00", "NoStopOver"));

    var departure = plan.events().get(2);
    Assertions.assertThat(departure.stopType()).isEqualTo(JourneyStopType.PASSENGER);
    Assertions.assertThat(departure.scheduledTime()).isEqualTo(LocalDateTime.parse("2026-06-05T10:30:30"));
    Assertions.assertThat(departure.scheduledTrack()).isEqualTo(1);
    Assertions.assertThat(departure.scheduledPlatform()).isEqualTo(2);
  }

  @Test
  void technicalStopWithoutStopTimeIsNoStop() {
    var plan = this.build(
      entry("Kraków Główny", "2026-06-05 10:00:00", "2026-06-05 10:00:00", "NoStopOver"),
      entry("Katowice", "2026-06-05 10:30:00", "2026-06-05 10:30:00", "NoncommercialStop"),
      entry("Katowice Zawodzie", "2026-06-05 10:40:00", "2026-06-05 10:40:00", "NoStopOver"));
    Assertions.assertThat(plan.events()).extracting(JourneyPlanEvent::stopType).containsOnly(JourneyStopType.NONE);
  }

  @Test
  void consecutiveEntriesAtTheSamePointAreMerged() {
    var plan = this.build(
      entry("Kraków Główny", "2026-06-05 09:50:00", "2026-06-05 09:50:00", "NoStopOver"),
      entry("Warszawa Grochów", "2026-06-05 10:00:00", "2026-06-05 10:00:00", "NoStopOver"),
      passengerEntry("Warszawa Grochów R5", "2026-06-05 10:02:00", "2026-06-05 10:03:00", 2, "I"),
      entry("Katowice", "2026-06-05 10:30:00", "2026-06-05 10:30:00", "NoStopOver"));
    Assertions.assertThat(plan.events())
      .extracting(JourneyPlanEvent::eventIndex, JourneyPlanEvent::scheduledTime, JourneyPlanEvent::stopType)
      .containsExactly(
        Assertions.tuple(0, LocalDateTime.parse("2026-06-05T09:50"), JourneyStopType.NONE),
        Assertions.tuple(100, LocalDateTime.parse("2026-06-05T10:00"), JourneyStopType.PASSENGER),
        Assertions.tuple(101, LocalDateTime.parse("2026-06-05T10:03"), JourneyStopType.PASSENGER),
        Assertions.tuple(300, LocalDateTime.parse("2026-06-05T10:30"), JourneyStopType.NONE));
  }

  @Test
  void timesContinueAcrossMidnightEvenIfTheUpstreamDateIsWrong() {
    var plan = this.build(
      entry("Kraków Główny", "2026-06-05 23:55:00", "2026-06-05 23:55:00", "NoStopOver"),
      entry("Katowice", "2026-06-05 00:05:00", "2026-06-05 00:05:00", "NoStopOver"));
    Assertions.assertThat(plan.lastEventTime()).isEqualTo(LocalDateTime.parse("2026-06-06T00:05"));
  }

  @Test
  void arrivalAtTheFirstKnownPointIsDropped() {
    var plan = this.build(
      entry("Unknown Point", "2026-06-05 09:50:00", "2026-06-05 09:50:00", "NoStopOver"),
      entry("Kraków Główny", "2026-06-05 10:00:00", "2026-06-05 10:01:00", "NoStopOver"),
      entry("Katowice", "2026-06-05 10:30:00", "2026-06-05 10:30:00", "NoStopOver"));
    Assertions.assertThat(plan.events())
      .extracting(JourneyPlanEvent::eventIndex, JourneyPlanEvent::eventType)
      .containsExactly(Assertions.tuple(0, JourneyEventType.DEPARTURE),
        Assertions.tuple(100, JourneyEventType.ARRIVAL));
    Assertions.assertThat(plan.firstEventTime()).isEqualTo(LocalDateTime.parse("2026-06-05T10:01"));
  }

  @Test
  void runWithLessThanTwoKnownPointsHasNoPlan() {
    var run = this.run(
      entry("Kraków Główny", "2026-06-05 10:00:00", "2026-06-05 10:00:00", "NoStopOver"),
      entry("Unknown Point", "2026-06-05 10:30:00", "2026-06-05 10:30:00", "NoStopOver"));
    Assertions.assertThat(this.timetableBuilder.build(SERVER_ID, run)).isEmpty();
  }

  @Test
  void timetableHashChangesOnlyWithThePlan() {
    var first = this.build(
      entry("Kraków Główny", "2026-06-05 10:00:00", "2026-06-05 10:00:00", "NoStopOver"),
      entry("Katowice", "2026-06-05 10:30:00", "2026-06-05 10:30:00", "NoStopOver"));
    var same = this.build(
      entry("Kraków Główny", "2026-06-05 10:00:00", "2026-06-05 10:00:00", "NoStopOver"),
      entry("Katowice", "2026-06-05 10:30:00", "2026-06-05 10:30:00", "NoStopOver"));
    var changed = this.build(
      entry("Kraków Główny", "2026-06-05 10:00:00", "2026-06-05 10:00:00", "NoStopOver"),
      entry("Katowice", "2026-06-05 10:31:00", "2026-06-05 10:31:00", "NoStopOver"));
    Assertions.assertThat(same.timetableHash()).isEqualTo(first.timetableHash());
    Assertions.assertThat(changed.timetableHash()).isNotEqualTo(first.timetableHash());
  }

  private JourneyPlan build(String... entries) {
    return this.timetableBuilder.build(SERVER_ID, this.run(entries)).orElseThrow();
  }

  private SimRailAwsTrainRun run(String... entries) {
    var json = """
      {
        "runId": "%s", "trainName": "ROJ - S1", "trainNoLocal": "12345", "trainNoInternational": "",
        "continuesAs": "", "trainLength": 100, "trainWeight": 200, "locoType": "EN57",
        "timetable": [%s]
      }
      """.formatted(UUID.randomUUID(), String.join(",", entries));
    return this.jsonMapper.readValue(json, SimRailAwsTrainRun.class);
  }
}
