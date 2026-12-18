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

package tools.simrail.backend.api.journey;

import java.time.Instant;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.simrail.backend.api.support.JourneyTestDataFactory;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyStopType;

/**
 * Scenarios of the realtime state of journeys. The collector stores only facts (plan events, confirmed events, the
 * journey status), these tests seed such facts and check the realtime state that the api derives from them.
 */
class JourneyRealtimeScenarioIntegrationTest extends JourneyIntegrationTest {

  private static final Instant SEEN = Instant.parse("2026-12-18T09:00:00Z");

  private MvcTestResult getJourney(UUID journeyId) {
    return this.mvc.get().uri("/sit-journeys/v3/{id}", journeyId).exchange();
  }

  @Test
  void delayIsPredictedUntilTheJourneyIsBackOnSchedule() {
    var journeyId = this.regionalJourney("10:00").firstSeen(SEEN).actual(0, "10:03:10").insert();
    Assertions.assertThat(this.getJourney(journeyId)).hasStatusOk().bodyJson().isLenientlyEqualTo(this.withEventIds(journeyId, """
      {
        "events": [
          {"index": 0, "realtimeTime": "2026-12-18T10:03:10", "realtimeTimeType": "REAL", "cancelled": false},
          {"index": 100, "realtimeTime": "2026-12-18T10:07:00", "realtimeTimeType": "PREDICTION", "cancelled": false},
          {"index": 101, "realtimeTime": "2026-12-18T10:08:00", "realtimeTimeType": "PREDICTION", "cancelled": false},
          {"index": 200, "realtimeTime": "2026-12-18T10:14:00", "realtimeTimeType": "PREDICTION", "cancelled": false},
          {"index": 201, "realtimeTime": "2026-12-18T10:15:00", "realtimeTimeType": "PREDICTION", "cancelled": false},
          {"index": 300, "realtimeTime": "2026-12-18T10:40:00", "realtimeTimeType": "SCHEDULE", "cancelled": false}
        ]
      }
      """));
  }

  @Test
  void skippedEventsAreCancelled() {
    var journeyId = this.regionalJourney("10:00")
      .firstSeen(SEEN)
      .actual(0, "10:00:00")
      .actual(200, "10:09:00")
      .insert();
    Assertions.assertThat(this.getJourney(journeyId)).bodyJson().isLenientlyEqualTo(this.withEventIds(journeyId, """
      {
        "cancelled": false,
        "events": [
          {"index": 0, "realtimeTimeType": "REAL", "cancelled": false},
          {"index": 100, "realtimeTimeType": "SCHEDULE", "cancelled": true},
          {"index": 101, "realtimeTimeType": "SCHEDULE", "cancelled": true},
          {"index": 200, "realtimeTimeType": "REAL", "cancelled": false},
          {"index": 201, "realtimeTimeType": "PREDICTION", "cancelled": false},
          {"index": 300, "cancelled": false}
        ]
      }
      """));
  }

  @Test
  void eventsAfterTheRemovalOfAJourneyAreCancelled() {
    var journeyId = this.regionalJourney("10:00")
      .firstSeen(SEEN)
      .removed(SEEN.plusSeconds(600))
      .actual(0, "10:00:00")
      .actual(100, "10:04:00")
      .insert();
    Assertions.assertThat(this.getJourney(journeyId)).bodyJson().isLenientlyEqualTo(this.withEventIds(journeyId, """
      {
        "lastSeenTime": "2026-12-18T09:10:00Z",
        "events": [
          {"index": 0, "cancelled": false},
          {"index": 100, "cancelled": false},
          {"index": 101, "realtimeTimeType": "SCHEDULE", "cancelled": true},
          {"index": 200, "realtimeTimeType": "SCHEDULE", "cancelled": true},
          {"index": 201, "realtimeTimeType": "SCHEDULE", "cancelled": true},
          {"index": 300, "realtimeTimeType": "SCHEDULE", "cancelled": true}
        ]
      }
      """));
  }

  @Test
  void allEventsOfACancelledJourneyAreCancelled() {
    var journeyId = this.regionalJourney("10:00").cancelled().insert();
    Assertions.assertThat(this.getJourney(journeyId))
      .bodyJson()
      .extractingPath("$.events[*].cancelled")
      .asArray()
      .containsOnly(true)
      .hasSize(6);
  }

  @Test
  void additionalEventsAreShownAndPredicted() {
    var journeyId = this.journeys.journey(this.serverId)
      .event(0, JourneyTestDataFactory.CZESTOCHOWA, JourneyEventType.DEPARTURE, "10:00", JourneyStopType.PASSENGER)
      .additionalStop(1, JourneyTestDataFactory.MYSZKOW, "10:05")
      .stop(100, JourneyTestDataFactory.PORAJ, "10:10", "10:15", JourneyStopType.PASSENGER)
      .firstSeen(SEEN)
      .actual(0, "10:00:00")
      .actual(1, "10:05:00")
      .insert();
    Assertions.assertThat(this.getJourney(journeyId)).bodyJson().isLenientlyEqualTo(this.withEventIds(journeyId, """
      {
        "events": [
          {"index": 0, "additional": false, "realtimeTimeType": "REAL"},
          {
            "index": 1,
            "type": "ARRIVAL",
            "point": {"name": "Myszków"},
            "stopType": "NONE",
            "additional": true,
            "realtimeTime": "2026-12-18T10:05:00",
            "realtimeTimeType": "REAL"
          },
          {"index": 2, "additional": true, "realtimeTime": "2026-12-18T10:06:00", "realtimeTimeType": "PREDICTION"},
          {"index": 100, "additional": false, "realtimeTime": "2026-12-18T10:11:00", "realtimeTimeType": "PREDICTION"},
          {"index": 101, "realtimeTime": "2026-12-18T10:15:00", "realtimeTimeType": "PREDICTION"}
        ]
      }
      """));
  }

  @Test
  void realtimePlatformOfTheArrivalIsUsedForTheDeparture() {
    var journeyId = this.regionalJourney("10:00")
      .firstSeen(SEEN)
      .actual(0, "10:00:00")
      .actual(100, "10:04:00")
      .actual(101, "10:04:00")
      .actual(200, "10:10:00", 3, 2)
      .insert();
    Assertions.assertThat(this.getJourney(journeyId)).bodyJson().isLenientlyEqualTo(this.withEventIds(journeyId, """
      {
        "events": [
          {"index": 0, "scheduledPassengerStop": {"track": 1, "platform": 1}},
          {"index": 100},
          {"index": 101},
          {
            "index": 200,
            "scheduledPassengerStop": {"track": 1, "platform": 1},
            "realtimePassengerStop": {"track": 3, "platform": 2}
          },
          {"index": 201, "realtimePassengerStop": {"track": 3, "platform": 2}},
          {"index": 300}
        ]
      }
      """));
    Assertions.assertThat(this.getJourney(journeyId)).bodyJson().doesNotHavePath("$.events[0].realtimePassengerStop");
    Assertions.assertThat(this.getJourney(journeyId)).bodyJson().doesNotHavePath("$.events[5].realtimePassengerStop");
  }
}
