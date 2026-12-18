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

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.stream.IntStream;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.wiremock.spring.InjectWireMock;
import tools.simrail.backend.api.support.JourneyTestDataFactory;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.vehicle.JourneyVehicle;
import tools.simrail.backend.common.vehicle.JourneyVehicleLoad;
import tools.simrail.backend.common.vehicle.JourneyVehicleStatus;

/**
 * Tests for reading single journeys and their sub-resources (vehicles, route).
 */
class JourneyApiIntegrationTest extends JourneyIntegrationTest {

  private static final Instant UPDATED_AT = Instant.parse("2026-12-18T09:15:30Z");
  private static final UUID WAGON = UUID.fromString("7fea9423-d8c3-47a9-be47-9327a472aea7");
  private static final UUID LOCOMOTIVE = UUID.fromString("5bdaf9f6-d812-4fcf-bb27-2dd67b4c2525");

  @InjectWireMock(BROUTER_MOCK)
  private WireMockServer bRouter;

  private static String httpDate(Instant instant) {
    return DateTimeFormatter.RFC_1123_DATE_TIME.format(instant.atOffset(ZoneOffset.UTC));
  }

  @Test
  void journeyContainsTransportAndAllEvents() {
    var journeyId = this.regionalJourney("10:00").line("S1").updatedAt(UPDATED_AT).insert();
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}", journeyId))
      .hasStatusOk()
      .bodyJson()
      .isLenientlyEqualTo("""
        {
          "id": "%s",
          "serverId": "%s",
          "lastUpdatedTime": "2026-12-18T09:15:30Z",
          "cancelled": false,
          "transport": {"category": "ROJ", "number": "14100", "type": "REGIONAL_TRAIN", "line": "S1"}
        }
        """.formatted(journeyId, this.serverId));

    var journey = this.mvc.get().uri("/sit-journeys/v3/{id}", journeyId).exchange();
    var eventIds = IntStream.of(0, 100, 101, 200, 201, 300)
      .mapToObj(index -> this.eventId(journeyId, index).toString())
      .toList();
    Assertions.assertThat(journey).bodyJson().extractingPath("$.events[*].id")
      .asArray()
      .containsExactlyElementsOf(eventIds);
    Assertions.assertThat(journey).bodyJson().isLenientlyEqualTo(this.withEventIds(journeyId, """
      {
        "events": [
          {
            "index": 0,
            "type": "DEPARTURE",
            "point": {
              "id": "e3e67982-9b50-492e-8738-45670ea59346",
              "name": "Częstochowa",
              "position": {"latitude": 50.8084279, "longitude": 19.1209688},
              "stopPlace": false,
              "playable": true
            },
            "scheduledTime": "2026-12-18T10:00:00",
            "realtimeTime": "2026-12-18T10:00:00",
            "realtimeTimeType": "SCHEDULE",
            "stopType": "PASSENGER",
            "scheduledPassengerStop": {"track": 1, "platform": 1},
            "maxSpeed": 120,
            "cancelled": false,
            "additional": false
          },
          {"index": 100, "type": "ARRIVAL", "point": {"name": "Częstochowa Raków", "stopPlace": true}},
          {"index": 101, "type": "DEPARTURE", "stopType": "NONE"},
          {"index": 200, "point": {"name": "Poraj"}, "scheduledTime": "2026-12-18T10:10:00"},
          {"index": 201, "scheduledTime": "2026-12-18T10:15:00"},
          {"index": 300, "type": "ARRIVAL", "point": {"name": "Zawiercie"}}
        ]
      }
      """));
  }

  @Test
  void unknownJourneyIsNotFound() {
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}", UUID.randomUUID()))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "JOURNEY_NOT_FOUND"}
        """);
  }

  @Test
  void malformedJourneyIdIsRejected() {
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}", "not-a-uuid")).hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void journeyIsNotReturnedIfNotModifiedSinceTheGivenTime() {
    var journeyId = this.regionalJourney("10:00").updatedAt(UPDATED_AT).insert();
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}", journeyId))
      .hasStatusOk()
      .hasHeader(HttpHeaders.LAST_MODIFIED, httpDate(UPDATED_AT));
    Assertions.assertThat(this.mvc.get()
        .uri("/sit-journeys/v3/{id}", journeyId)
        .header(HttpHeaders.IF_MODIFIED_SINCE, httpDate(UPDATED_AT)))
      .hasStatus(HttpStatus.NOT_MODIFIED);
    Assertions.assertThat(this.mvc.get()
        .uri("/sit-journeys/v3/{id}", journeyId)
        .header(HttpHeaders.IF_MODIFIED_SINCE, httpDate(UPDATED_AT.minusSeconds(60))))
      .hasStatusOk();
  }

  @Test
  void journeyIncludesLiveDataWhileDriving() {
    var journeyId = this.regionalJourney("10:00").firstSeen(UPDATED_AT).actual(0, "10:01:00").insert();
    this.driveJourney(journeyId, 87);
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}", journeyId))
      .hasStatusOk()
      .bodyJson()
      .isLenientlyEqualTo("""
        {
          "firstSeenTime": "2026-12-18T09:15:30Z",
          "live": {
            "speed": 87,
            "position": {"latitude": 50.7, "longitude": 19.2},
            "driver": {"id": "76561198000000000", "platform": "STEAM"},
            "nextSignal": {"id": "L1_123", "distance": 800}
          }
        }
        """);
  }

  @Test
  void batchReturnsOnlyKnownJourneys() {
    var first = this.regionalJourney("10:00").insert();
    var second = this.regionalJourney("11:00").insert();
    var request = this.mvc.post()
      .uri("/sit-journeys/v3/batch")
      .contentType(MediaType.APPLICATION_JSON)
      .content("""
        {"ids": ["%s", "%s", "%s"]}
        """.formatted(first, second, UUID.randomUUID()));
    Assertions.assertThat(request)
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$[*].id")
      .asArray()
      .containsExactlyInAnyOrder(first.toString(), second.toString());
  }

  @Test
  void batchWithoutIdsIsRejected() {
    var request = this.mvc.post()
      .uri("/sit-journeys/v3/batch")
      .contentType(MediaType.APPLICATION_JSON)
      .content("""
        {"ids": []}
        """);
    Assertions.assertThat(request)
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST"}
        """);
  }

  @Test
  void activeJourneysOfAServerContainTheirLiveData() {
    var driving = this.regionalJourney("10:00").firstSeen(UPDATED_AT).actual(0, "10:00:00").insert();
    this.regionalJourney("11:00").insert();
    this.driveJourney(driving, 54);
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/active").param("serverId", this.serverId.toString()))
      .hasStatusOk()
      .bodyJson()
      .isLenientlyEqualTo("""
        [
          {
            "journey": {
              "id": "%s",
              "origin": {"point": {"name": "Częstochowa"}, "cancelled": false},
              "destination": {"point": {"name": "Zawiercie"}, "cancelled": false}
            },
            "live": {"speed": 54}
          }
        ]
        """.formatted(driving));
  }

  @Test
  void activeJourneysOfUnknownServerAreNotFound() {
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/active").param("serverId", UUID.randomUUID().toString()))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "SERVER_NOT_FOUND"}
        """);
  }

  @Test
  void vehiclesAreOrderedByTheirIndex() {
    var journeyId = this.regionalJourney("10:00")
      .updatedAt(UPDATED_AT)
      .vehicles(
        JourneyVehicleStatus.PREDICTION,
        new JourneyVehicle(1, WAGON, 20_000, JourneyVehicleLoad.COAL),
        new JourneyVehicle(0, LOCOMOTIVE, null, null))
      .insert();

    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}/vehicles", journeyId))
      .hasStatusOk()
      .bodyJson()
      .isLenientlyEqualTo("""
        {
          "journeyId": "%s",
          "status": "PREDICTION",
          "lastUpdatedTime": "2026-12-18T09:15:30Z",
          "vehicles": [
            {"index": 0, "railcar": {"id": "%s", "displayName": "CD163 021-9", "type": "LOCOMOTIVE"}},
            {
              "index": 1,
              "railcar": {"id": "%s", "displayName": "A9mnouz 6151 1970 214-5", "type": "WAGON"},
              "loadWeight": 20000,
              "load": "COAL"
            }
          ]
        }
        """.formatted(journeyId, LOCOMOTIVE, WAGON));
  }

  @Test
  void vehiclesWithUnknownRailcarsAreSkipped() {
    var journeyId = this.regionalJourney("10:00")
      .vehicles(
        JourneyVehicleStatus.REAL,
        new JourneyVehicle(0, LOCOMOTIVE, null, null),
        new JourneyVehicle(1, UUID.randomUUID(), null, null),
        new JourneyVehicle(2, WAGON, null, null))
      .insert();
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}/vehicles", journeyId))
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$.vehicles[*].index")
      .asArray()
      .containsExactly(0, 2);
  }

  @Test
  void vehiclesOfJourneyWithoutCompositionAreNotFound() {
    var journeyId = this.regionalJourney("10:00").insert();
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}/vehicles", journeyId))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "VEHICLE_SEQUENCE_NOT_FOUND"}
        """);
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}/vehicles", UUID.randomUUID()))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "JOURNEY_NOT_FOUND"}
        """);
  }

  @Test
  void routeContainsTheStopsAndThePolylineFromBRouter() {
    this.bRouter.stubFor(WireMock.get(WireMock.urlPathEqualTo("/brouter"))
      .withQueryParam("profile", WireMock.equalTo("rail"))
      .withQueryParam("format", WireMock.equalTo("geojson"))
      .willReturn(WireMock.okJson("""
        {"type": "FeatureCollection", "features": [{"geometry": {"coordinates": [[19.12, 50.80], [19.42, 50.48]]}}]}
        """)));
    var journeyId = this.regionalJourney("10:00").insert();

    var route = this.mvc.get().uri("/sit-journeys/v3/{id}/route", journeyId).exchange();
    Assertions.assertThat(route).hasStatusOk().hasContentTypeCompatibleWith("application/geo+json");
    Assertions.assertThat(route).bodyJson().extractingPath("$.features[*].properties.name")
      .asArray()
      .containsExactly("Częstochowa", "Częstochowa Raków", "Poraj", "Zawiercie");
    Assertions.assertThat(route).bodyJson().isLenientlyEqualTo("""
      {
        "type": "FeatureCollection",
        "metadata": {"journeyId": "%s"},
        "features": [
          {
            "type": "Feature",
            "geometry": {"type": "Point", "coordinates": [19.1209688, 50.8084279]},
            "properties": {"name": "Częstochowa", "stopPlace": false, "inPlayableBorder": true}
          },
          {"properties": {"name": "Częstochowa Raków", "stopPlace": true}},
          {"properties": {"name": "Poraj"}},
          {"properties": {"name": "Zawiercie"}},
          {"type": "Feature", "geometry": {"type": "LineString", "coordinates": [[19.12, 50.8], [19.42, 50.48]]}}
        ]
      }
      """.formatted(journeyId));
  }

  @Test
  void routeFallsBackToStraightLinesOnlyIfAllowed() {
    this.bRouter.stubFor(WireMock.get(WireMock.urlPathEqualTo("/brouter")).willReturn(WireMock.serverError()));
    var journeyId = this.regionalJourney("10:00").insert();

    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}/route", journeyId))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "ROUTE_NOT_FOUND"}
        """);
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}/route", journeyId).param("allowFallback", "true"))
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$.features[4].geometry.coordinates")
      .asArray()
      .hasSize(4);
  }

  @Test
  void routeExcludesCancelledAndAdditionalEventsByDefault() {
    this.bRouter.stubFor(WireMock.get(WireMock.urlPathEqualTo("/brouter")).willReturn(WireMock.serverError()));
    var journeyId = this.journeys.journey(this.serverId)
      .event(0, JourneyTestDataFactory.CZESTOCHOWA, JourneyEventType.DEPARTURE, "10:00", JourneyStopType.PASSENGER)
      .additionalStop(1, JourneyTestDataFactory.MYSZKOW, "10:20")
      .stop(100, JourneyTestDataFactory.PORAJ, "10:10", "10:11", JourneyStopType.PASSENGER)
      .event(200, JourneyTestDataFactory.ZAWIERCIE, JourneyEventType.ARRIVAL, "10:40", JourneyStopType.PASSENGER)
      .actual(0, "10:00")
      .actual(1, "10:20")
      .actual(200, "10:45")
      .insert();

    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}/route", journeyId).param("allowFallback", "true"))
      .bodyJson()
      .extractingPath("$.features[*].properties.name")
      .asArray()
      .containsExactly("Częstochowa", "Zawiercie");
    Assertions.assertThat(this.mvc.get().uri("/sit-journeys/v3/{id}/route", journeyId)
        .param("allowFallback", "true")
        .param("includeCancelled", "true")
        .param("includeAdditional", "true"))
      .bodyJson()
      .extractingPath("$.features[*].properties.name")
      .asArray()
      .containsExactly("Częstochowa", "Myszków", "Poraj", "Zawiercie");
  }
}
