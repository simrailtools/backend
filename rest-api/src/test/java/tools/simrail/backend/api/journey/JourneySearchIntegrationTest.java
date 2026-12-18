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

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.simrail.backend.api.support.JourneyTestDataFactory;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.journey.JourneyTransportType;
import tools.simrail.backend.common.vehicle.JourneyVehicle;
import tools.simrail.backend.common.vehicle.JourneyVehicleStatus;

/**
 * Tests for searching journeys: by transport, by vehicles and by entries into the playable area.
 */
class JourneySearchIntegrationTest extends JourneyIntegrationTest {

  private static final UUID WAGON = UUID.randomUUID();
  private static final UUID LOCOMOTIVE = UUID.randomUUID();

  private static String nextCursor(String responseBody) {
    return JsonPath.read(responseBody, "$.nextCursor");
  }

  @Test
  void searchByNumberIsPaginatedAndOrderedByDeparture() throws Exception {
    var late = this.regionalJourney("12:00").insert();
    var early = this.regionalJourney("08:00").insert();
    var middle = this.regionalJourney("10:00").insert();
    this.regionalJourney("09:00").transport("ROJ", "14200", JourneyTransportType.REGIONAL_TRAIN).insert();

    var firstPage = this.mvc.get().uri("/sit-journeys/v3/search")
      .param("serverId", this.serverId.toString())
      .param("date", "2026-12-18")
      .param("number", "14100")
      .param("limit", "2")
      .exchange();
    Assertions.assertThat(firstPage).hasStatusOk().bodyJson().extractingPath("$.items[*].id")
      .asArray()
      .containsExactly(early.toString(), middle.toString());

    var cursor = nextCursor(firstPage.getResponse().getContentAsString(StandardCharsets.UTF_8));
    var secondPage = this.mvc.get().uri("/sit-journeys/v3/search")
      .param("serverId", this.serverId.toString())
      .param("date", "2026-12-18")
      .param("number", "14100")
      .param("limit", "2")
      .param("cursor", cursor);
    Assertions.assertThat(secondPage).hasStatusOk().bodyJson().extractingPath("$.items[*].id")
      .asArray()
      .containsExactly(late.toString());
    Assertions.assertThat(secondPage).bodyJson().doesNotHavePath("$.nextCursor");
  }

  @Test
  void searchReturnsSummariesWithTerminalEvents() {
    var journeyId = this.regionalJourney("10:00")
      .line("S1")
      .firstSeen(Instant.parse("2026-12-18T09:00:00Z"))
      .removed(Instant.parse("2026-12-18T09:05:00Z"))
      .actual(0, "10:00")
      .insert();
    var request = this.mvc.get().uri("/sit-journeys/v3/search")
      .param("serverId", this.serverId.toString())
      .param("line", "S1");
    Assertions.assertThat(request).hasStatusOk().bodyJson().isLenientlyEqualTo("""
      {
        "items": [
          {
            "id": "%s",
            "serverId": "%s",
            "firstSeenTime": "2026-12-18T09:00:00Z",
            "lastSeenTime": "2026-12-18T09:05:00Z",
            "cancelled": false,
            "transport": {"category": "ROJ", "number": "14100", "type": "REGIONAL_TRAIN", "line": "S1"},
            "origin": {
              "point": {"id": "e3e67982-9b50-492e-8738-45670ea59346", "name": "Częstochowa", "playable": true},
              "scheduledTime": "2026-12-18T10:00:00",
              "cancelled": false
            },
            "destination": {"point": {"name": "Zawiercie"}, "cancelled": true}
          }
        ]
      }
      """.formatted(journeyId, this.serverId));
  }

  @Test
  void searchFiltersByCategoryAndType() {
    this.regionalJourney("10:00").insert();
    var cargo = this.regionalJourney("11:00")
      .transport("TME", "14100", JourneyTransportType.NATIONAL_CARGO_TRAIN)
      .insert();
    var request = this.mvc.get().uri("/sit-journeys/v3/search")
      .param("serverId", this.serverId.toString())
      .param("date", "2026-12-18")
      .param("number", "14100")
      .param("category", "TME")
      .param("types", "NATIONAL_CARGO_TRAIN", "INTER_NATIONAL_CARGO_TRAIN");
    Assertions.assertThat(request).hasStatusOk().bodyJson().extractingPath("$.items[*].id")
      .asArray()
      .containsExactly(cargo.toString());
  }

  @Test
  void searchOnOtherDateIsEmpty() {
    this.regionalJourney("10:00").insert();
    var request = this.mvc.get().uri("/sit-journeys/v3/search")
      .param("serverId", this.serverId.toString())
      .param("date", "2026-12-19")
      .param("number", "14100");
    Assertions.assertThat(request).hasStatusOk().bodyJson().isStrictlyEqualTo("""
      {"items": []}
      """);
  }

  @Test
  void searchRequiresNumberOrLine() {
    var request = this.mvc.get().uri("/sit-journeys/v3/search").param("serverId", this.serverId.toString());
    Assertions.assertThat(request)
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "MISSING_SEARCH_CRITERIA"}
        """);
  }

  @Test
  void searchRejectsInvalidParameters() {
    var invalidNumber = this.mvc.get().uri("/sit-journeys/v3/search")
      .param("serverId", this.serverId.toString())
      .param("number", "1");
    Assertions.assertThat(invalidNumber)
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST"}
        """);

    var invalidLimit = this.mvc.get().uri("/sit-journeys/v3/search")
      .param("serverId", this.serverId.toString())
      .param("number", "14100")
      .param("limit", "101");
    Assertions.assertThat(invalidLimit).hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void searchRejectsInvalidCursor() {
    var request = this.mvc.get().uri("/sit-journeys/v3/search")
      .param("serverId", this.serverId.toString())
      .param("number", "14100")
      .param("cursor", "bm90LWEtY3Vyc29y");
    Assertions.assertThat(request)
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_CURSOR"}
        """);
  }

  @Test
  void searchByVehiclesRequiresAllRailcars() {
    var journeyId = this.regionalJourney("10:00")
      .vehicles(
        JourneyVehicleStatus.REAL,
        new JourneyVehicle(0, LOCOMOTIVE, null, null),
        new JourneyVehicle(1, WAGON, null, null))
      .insert();
    this.regionalJourney("11:00")
      .vehicles(JourneyVehicleStatus.PREDICTION, new JourneyVehicle(0, LOCOMOTIVE, null, null))
      .insert();

    var bothRailcars = this.mvc.get().uri("/sit-journeys/v3/search/by-vehicles")
      .param("serverId", this.serverId.toString())
      .param("date", "2026-12-18")
      .param("railcarIds", LOCOMOTIVE.toString(), WAGON.toString());
    Assertions.assertThat(bothRailcars).hasStatusOk().bodyJson().extractingPath("$.items[*].id")
      .asArray()
      .containsExactly(journeyId.toString());

    var locomotiveOnly = this.mvc.get().uri("/sit-journeys/v3/search/by-vehicles")
      .param("serverId", this.serverId.toString())
      .param("date", "2026-12-18")
      .param("railcarIds", LOCOMOTIVE.toString());
    Assertions.assertThat(locomotiveOnly).hasStatusOk().bodyJson().extractingPath("$.items").asArray().hasSize(2);
  }

  @Test
  void searchByVehiclesRequiresRailcars() {
    var request = this.mvc.get().uri("/sit-journeys/v3/search/by-vehicles").param("serverId", this.serverId.toString());
    Assertions.assertThat(request).hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void playableEntriesArePaginatedAndOrderedByEntryTime() throws Exception {
    var first = this.regionalJourney("10:00").outsidePlayableArea(0).insert();
    var second = this.regionalJourney("10:10").insert();
    this.regionalJourney("10:30").outsidePlayableArea(0).insert();

    var firstPage = this.mvc.get().uri("/sit-journeys/v3/playable-entries")
      .param("serverId", this.serverId.toString())
      .param("limit", "1")
      .exchange();
    Assertions.assertThat(firstPage).hasStatusOk().bodyJson().isLenientlyEqualTo("""
      {
        "items": [
          {
            "journey": {"id": "%s", "origin": {"point": {"playable": false}}},
            "entryEvent": {
              "point": {"name": "Częstochowa Raków", "playable": true},
              "scheduledTime": "2026-12-18T10:04:00",
              "cancelled": false
            }
          }
        ]
      }
      """.formatted(first));

    var cursor = nextCursor(firstPage.getResponse().getContentAsString(StandardCharsets.UTF_8));
    var secondPage = this.mvc.get().uri("/sit-journeys/v3/playable-entries")
      .param("serverId", this.serverId.toString())
      .param("limit", "1")
      .param("cursor", cursor);
    Assertions.assertThat(secondPage).hasStatusOk().bodyJson().isLenientlyEqualTo("""
      {"items": [{"journey": {"id": "%s"}, "entryEvent": {"point": {"name": "Częstochowa"}}}]}
      """.formatted(second));
    Assertions.assertThat(secondPage).bodyJson().doesNotHavePath("$.nextCursor");
  }

  @Test
  void playableEntriesCanBeFilteredByCategory() {
    this.regionalJourney("10:00").insert();
    var cargo = this.journeys.journey(this.serverId)
      .transport("TME", "44100", JourneyTransportType.NATIONAL_CARGO_TRAIN)
      .event(0, JourneyTestDataFactory.CZESTOCHOWA, JourneyEventType.DEPARTURE, "10:05", JourneyStopType.NONE)
      .event(100, JourneyTestDataFactory.ZAWIERCIE, JourneyEventType.ARRIVAL, "10:50", JourneyStopType.NONE)
      .insert();

    var request = this.mvc.get().uri("/sit-journeys/v3/playable-entries")
      .param("serverId", this.serverId.toString())
      .param("from", "2026-12-18T10:00:00")
      .param("to", "2026-12-18T11:00:00")
      .param("category", "TME");
    Assertions.assertThat(request).hasStatusOk().bodyJson().extractingPath("$.items[*].journey.id")
      .asArray()
      .containsExactly(cargo.toString());
  }

  @Test
  void playableEntriesRejectInvalidTimeWindow() {
    var request = this.mvc.get().uri("/sit-journeys/v3/playable-entries")
      .param("serverId", this.serverId.toString())
      .param("from", "2026-12-18T10:00:00")
      .param("to", "2026-12-18T09:00:00");
    Assertions.assertThat(request)
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_TIME_WINDOW"}
        """);
  }

  @Test
  void searchesOnUnknownServerWithoutTimeAreEmpty() {
    var unknownServer = UUID.randomUUID().toString();
    Assertions.assertThat(this.mvc.get()
        .uri("/sit-journeys/v3/search")
        .param("serverId", unknownServer)
        .param("number", "14100"))
      .hasStatusOk()
      .bodyJson()
      .isStrictlyEqualTo("""
        {"items": []}
        """);
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/playable-entries").param("serverId", unknownServer))
      .hasStatusOk()
      .bodyJson()
      .isStrictlyEqualTo("""
        {"items": []}
        """);
  }
}
