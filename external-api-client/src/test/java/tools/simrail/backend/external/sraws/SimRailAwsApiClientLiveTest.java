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

package tools.simrail.backend.external.sraws;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Set;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.simrail.backend.external.sraws.model.SimRailAwsTimetableEntry;
import tools.simrail.backend.external.support.LiveApiClientTest;
import tools.simrail.backend.external.util.JsonFieldValidator;

class SimRailAwsApiClientLiveTest extends LiveApiClientTest {

  private static final Set<String> RUN_EXPECTED_KEYS = Set.of(
    "trainNoLocal",
    "trainNoInternational",
    "trainName",
    "startStation",
    "startsAt",
    "endStation",
    "endsAt",
    "locoType",
    "trainLength",
    "trainWeight",
    "continuesAs",
    "runId",
    "timetable");
  private static final Set<String> TIMETABLE_EXPECTED_KEYS = Set.of(
    "nameOfPoint",
    "nameForPerson",
    "pointId",
    "supervisedBy",
    "radioChanels",
    "displayedTrainNumber",
    "arrivalTime",
    "departureTime",
    "stopType",
    "line",
    "platform",
    "track",
    "trainType",
    "mileage",
    "maxSpeed",
    "stationCategory");
  private static final Set<String> STOP_TYPES_EXPECTED = Set.of("NoStopOver", "CommercialStop", "NoncommercialStop");

  @Autowired
  private SimRailAwsApiClient client;
  @Autowired
  private SimRailIntAwsApiClient contentClient;

  @Test
  void serverTimeOffset() {
    Assertions.assertThat(ZoneOffset.ofHours(this.client.getServerTimeOffset("de1"))).isNotNull();
    Assertions.assertThat(ZoneOffset.ofHours(this.client.getServerTimeOffset("pl1"))).isNotNull();
  }

  @Test
  void serverTimeMillis() {
    var offset = ZoneOffset.ofHours(this.client.getServerTimeOffset("de1"));
    var response = this.client.getServerTimeMillis("de1");
    Assertions.assertThat(response.getStatusCode().value()).isEqualTo(200);

    var serverTime = Instant.ofEpochMilli(Long.parseLong(response.getBody()));
    var inServerTimezone = OffsetDateTime.ofInstant(serverTime, ZoneOffset.UTC).withOffsetSameLocal(offset);
    Assertions.assertThat(inServerTimezone.getYear()).isGreaterThanOrEqualTo(2024);
  }

  @Test
  void trainRuns() {
    var runs = this.client.getTrainRuns("de1");
    Assertions.assertThat(runs).isNotEmpty().allSatisfy(run -> {
      Assertions.assertThat(run.runId()).isNotNull();
      Assertions.assertThat(run.trainDisplayName()).isNotNull();
      Assertions.assertThat(run.trainNumber()).containsOnlyDigits();
      Assertions.assertThat(run.trainNumberInternational()).isEmpty();
      Assertions.assertThat(run.continuationTrainNumber()).isEmpty();
      Assertions.assertThat(run.length()).isNotNegative();
      Assertions.assertThat(run.weight()).isNotNegative();

      var timetable = run.timetable();
      Assertions.assertThat(timetable).isNotEmpty();
      for (var index = 0; index < timetable.size(); index++) {
        var isLastEntry = index == timetable.size() - 1;
        this.assertValidTimetableEntry(timetable.get(index), index == 0, isLastEntry);
      }
    });
  }

  @Test
  void timetableHasExactlyTheKnownKeys() throws Exception {
    try (var httpClient = HttpClient.newHttpClient()) {
      var request = HttpRequest
        .newBuilder(URI.create("https://api.simrail.eu:8082/api/getAllTimetables?serverCode=de1"))
        .build();
      var response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
      Assertions.assertThat(response.statusCode()).isEqualTo(200);

      var runs = new JsonMapper().readTree(response.body());
      Assertions.assertThat(runs).isInstanceOf(ArrayNode.class);
      for (var run : runs) {
        var runObject = (ObjectNode) run;
        JsonFieldValidator.assertContainsExactlyKeys(runObject, RUN_EXPECTED_KEYS);
        for (var entry : runObject.get("timetable")) {
          var entryObject = (ObjectNode) entry;
          JsonFieldValidator.assertContainsExactlyKeys(entryObject, TIMETABLE_EXPECTED_KEYS);
          Assertions.assertThat(entryObject.get("stopType").asString()).isIn(STOP_TYPES_EXPECTED);
        }
      }
    }
  }

  @Test
  void trainThumbnail() throws IOException {
    var thumbnail = this.contentClient.getTrainThumbnail("ET25-002");
    try (var stream = new ByteArrayInputStream(thumbnail)) {
      var image = ImageIO.read(stream);
      Assertions.assertThat(image.getType()).isEqualTo(BufferedImage.TYPE_3BYTE_BGR);
      Assertions.assertThat(image.getHeight()).isEqualTo(720);
      Assertions.assertThat(image.getWidth()).isEqualTo(1699);
    }
  }

  private void assertValidTimetableEntry(SimRailAwsTimetableEntry entry, boolean firstEntry, boolean lastEntry) {
    Assertions.assertThat(entry.trainType()).isNotEmpty();
    Assertions.assertThat(entry.trainNumber()).isNotEmpty();
    Assertions.assertThat(entry.pointId()).isNotEmpty();
    Assertions.assertThat(entry.pointName()).isNotEmpty();
    Assertions.assertThat(entry.prettyPointName()).isNotEmpty();
    Assertions.assertThat(entry.pointMileage()).isNotNaN();
    Assertions.assertThat(entry.stopType()).isNotNull();
    Assertions.assertThat(entry.departureLine()).isNotNegative();
    Assertions.assertThat(entry.trainMaxAllowedSpeed()).isNotNegative();

    // all entries have an arrival and departure time (departure not before arrival), except the first and last entry
    if (!firstEntry) {
      Assertions.assertThat(entry.arrivalTime()).isNotNull();
    }
    if (!lastEntry) {
      Assertions.assertThat(entry.departureTime()).isNotNull();
    }
    if (!firstEntry && !lastEntry) {
      Assertions.assertThat(entry.departureTime()).isAfterOrEqualTo(entry.arrivalTime());
    }

    // either both or none of the stop information is present
    Assertions.assertThat(entry.stopTrack() == null).isEqualTo(entry.stopPlatform() == null);
    if (entry.stopType() == SimRailAwsTimetableEntry.StopType.PH) {
      Assertions.assertThat(entry.stationCategory()).hasSize(1).matches("[A-E]");
    }

    // the radio channel is either a single space, one channel or multiple channels split by a comma
    Predicate<String> isValidChannel = channel -> channel.matches("R\\d");
    var channels = entry.radioChannels();
    Assertions.assertThat(channels.isBlank()
      || isValidChannel.test(channels)
      || Arrays.stream(channels.split(", ")).allMatch(isValidChannel)).isTrue();
  }
}
