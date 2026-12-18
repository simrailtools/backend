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

package tools.simrail.backend.api.board;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.simrail.backend.api.journey.JourneyIntegrationTest;
import tools.simrail.backend.api.support.JourneyTestDataFactory;
import tools.simrail.backend.common.journey.JourneyTransportType;

/**
 * Tests for the arrival and departure boards. The server time is 10:00, so the default window is 10:00 to 10:30.
 */
class BoardApiIntegrationTest extends JourneyIntegrationTest {

  private static final Instant SEEN = Instant.parse("2026-12-18T09:00:00Z");

  private String boardUri(String board, UUID pointId) {
    return "/sit-boards/v3/" + board + "?pointId=" + pointId;
  }

  @Test
  void departuresGoViaTheFollowingArrivals() {
    var journeyId = this.regionalJourney("10:00").insert();
    var request = this.mvc.get().uri(this.boardUri("departures", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString());
    Assertions.assertThat(request).hasStatusOk().bodyJson().isLenientlyEqualTo(this.withEventIds(journeyId, """
      [
        {
          "journeyId": "%s",
          "eventIndex": 201,
          "scheduledTime": "2026-12-18T10:15:00",
          "realtimeTime": "2026-12-18T10:15:00",
          "realtimeTimeType": "SCHEDULE",
          "stopType": "PASSENGER",
          "scheduledPassengerStop": {"track": 1, "platform": 1},
          "maxSpeed": 120,
          "cancelled": false,
          "additional": false,
          "transport": {"category": "ROJ", "number": "14100", "type": "REGIONAL_TRAIN"},
          "via": [
            {
              "pointId": "6840caa1-ef46-4cc4-93fb-0f26abf7c7d9",
              "pointName": "Zawiercie",
              "passengerStop": true,
              "cancelled": false,
              "additional": false
            }
          ]
        }
      ]
      """.formatted(journeyId)));
  }

  @Test
  void arrivalsGoViaThePreviousDepartures() {
    this.regionalJourney("10:00").insert();
    var request = this.mvc.get().uri(this.boardUri("arrivals", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString());
    Assertions.assertThat(request).hasStatusOk().bodyJson().extractingPath("$[0].via[*].pointName")
      .asArray()
      .containsExactly("Częstochowa", "Częstochowa Raków");
    Assertions.assertThat(request).bodyJson().extractingPath("$[0].via[*].passengerStop")
      .asArray()
      .containsExactly(true, false);
  }

  @Test
  void delayedActiveJourneyIsListedByItsPrediction() {
    var journeyId = this.regionalJourney("09:40").firstSeen(SEEN).actual(0, "10:00:00").insert();
    this.driveJourney(journeyId, 100);

    var request = this.mvc.get().uri(this.boardUri("arrivals", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString());
    Assertions.assertThat(request).hasStatusOk().bodyJson().isLenientlyEqualTo(this.withEventIds(journeyId, """
      [
        {
          "journeyId": "%s",
          "eventIndex": 200,
          "scheduledTime": "2026-12-18T09:50:00",
          "realtimeTime": "2026-12-18T10:11:00",
          "realtimeTimeType": "PREDICTION"
        }
      ]
      """.formatted(journeyId)));
  }

  @Test
  void confirmedJourneyIsListedByItsActualTime() {
    var journeyId = this.regionalJourney("09:40")
      .firstSeen(SEEN)
      .actual(0, "09:40:00")
      .actual(200, "10:02:00", 2, 1)
      .removed(SEEN.plusSeconds(3600))
      .insert();

    var request = this.mvc.get().uri(this.boardUri("arrivals", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString());
    Assertions.assertThat(request).hasStatusOk().bodyJson().isLenientlyEqualTo(this.withEventIds(journeyId, """
      [
        {
          "journeyId": "%s",
          "realtimeTime": "2026-12-18T10:02:00",
          "realtimeTimeType": "REAL",
          "realtimePassengerStop": {"track": 2, "platform": 1},
          "cancelled": false,
          "via": [
            {"pointName": "Częstochowa", "cancelled": false},
            {"pointName": "Częstochowa Raków", "cancelled": true}
          ]
        }
      ]
      """.formatted(journeyId)));
  }

  @Test
  void entriesAreSortedByTheRequestedTime() {
    var late = this.regionalJourney("10:00").firstSeen(SEEN).actual(200, "10:25:00").insert();
    var onTime = this.regionalJourney("10:05").insert();

    var byRealtime = this.mvc.get()
      .uri(this.boardUri("arrivals", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString());
    Assertions.assertThat(byRealtime).hasStatusOk().bodyJson().extractingPath("$[*].journeyId")
      .asArray()
      .containsExactly(onTime.toString(), late.toString());

    var bySchedule = this.mvc.get().uri(this.boardUri("arrivals", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString())
      .param("sort", "SCHEDULED_TIME");
    Assertions.assertThat(bySchedule).hasStatusOk().bodyJson().extractingPath("$[*].journeyId")
      .asArray()
      .containsExactly(late.toString(), onTime.toString());
  }

  @Test
  void entriesOutsideTheWindowOrOfOtherTypesAreExcluded() {
    var regional = this.regionalJourney("10:00").insert();
    this.regionalJourney("10:05").transport("TME", "44100", JourneyTransportType.NATIONAL_CARGO_TRAIN).insert();
    this.regionalJourney("11:00").insert();

    var request = this.mvc.get().uri(this.boardUri("arrivals", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString())
      .param("from", "2026-12-18T10:05:00")
      .param("to", "2026-12-18T10:35:00")
      .param("types", "REGIONAL_TRAIN");
    Assertions.assertThat(request).hasStatusOk().bodyJson().extractingPath("$[*].journeyId")
      .asArray()
      .containsExactly(regional.toString());
  }

  @Test
  void cancelledJourneysAreListedAsCancelled() {
    this.regionalJourney("10:00").cancelled().insert();
    var request = this.mvc.get().uri(this.boardUri("departures", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString());
    Assertions.assertThat(request).hasStatusOk().bodyJson().isLenientlyEqualTo("""
      [{"cancelled": true, "via": [{"cancelled": true}]}]
      """);
  }

  @Test
  void unknownPointOrServerIsNotFound() {
    var unknownPoint = this.mvc.get().uri(this.boardUri("arrivals", UUID.randomUUID()))
      .param("serverId", this.serverId.toString());
    Assertions.assertThat(unknownPoint)
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "POINT_NOT_FOUND"}
        """);

    var unknownServer = this.mvc.get().uri(this.boardUri("arrivals", JourneyTestDataFactory.PORAJ))
      .param("serverId", UUID.randomUUID().toString());
    Assertions.assertThat(unknownServer)
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "SERVER_NOT_FOUND"}
        """);
  }

  @Test
  void invalidTimeWindowsAreRejected() {
    var tooLong = this.mvc.get().uri(this.boardUri("arrivals", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString())
      .param("from", "2026-12-18T10:00:00")
      .param("to", "2026-12-18T16:01:00");
    var endBeforeStart = this.mvc.get().uri(this.boardUri("arrivals", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString())
      .param("from", "2026-12-18T10:00:00")
      .param("to", "2026-12-18T10:00:00");
    var tooFarInThePast = this.mvc.get().uri(this.boardUri("departures", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString())
      .param("from", "2026-12-03T09:59:00");
    var tooFarInTheFuture = this.mvc.get().uri(this.boardUri("departures", JourneyTestDataFactory.PORAJ))
      .param("serverId", this.serverId.toString())
      .param("from", "2026-12-19T10:01:00");

    for (var request : List.of(tooLong, endBeforeStart, tooFarInThePast, tooFarInTheFuture)) {
      Assertions.assertThat(request)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .isLenientlyEqualTo("""
          {"code": "INVALID_TIME_WINDOW"}
          """);
    }
  }
}
