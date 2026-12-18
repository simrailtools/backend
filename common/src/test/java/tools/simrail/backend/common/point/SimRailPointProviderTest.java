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

package tools.simrail.backend.common.point;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Gatherers;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.locationtech.jts.geom.Coordinate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.json.JsonMapper;
import tools.simrail.backend.common.TimetableHolder;
import tools.simrail.backend.common.util.GeoUtil;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, classes = {
  SimRailPointProvider.class,
  JacksonAutoConfiguration.class,
})
class SimRailPointProviderTest {

  @Autowired
  private JsonMapper jsonMapper;
  @Autowired
  private SimRailPointProvider pointProvider;

  @Test
  void testPointsWereLoaded() {
    Assertions.assertThat(this.pointProvider.getPoints()).hasSize(953);
  }

  @Test
  void testPointNamesAreUnique() {
    Assertions.assertThat(this.pointProvider.getPoints()).extracting(SimRailPoint::name).doesNotHaveDuplicates();
  }

  @Test
  void testPointPrefixesAreUnique() {
    Assertions.assertThat(this.pointProvider.getPoints())
      .extracting(SimRailPoint::prefix)
      .filteredOn(Objects::nonNull)
      .doesNotHaveDuplicates();
  }

  @Test
  void testPointOsmNodeIdsAreUnique() {
    Assertions.assertThat(this.pointProvider.getPoints()).extracting(SimRailPoint::osmNodeId).doesNotHaveDuplicates();
  }

  @Test
  void testAllPointsHaveAUniqueInternalId() {
    Assertions.assertThat(this.pointProvider.getPoints()).extracting(SimRailPoint::id).doesNotHaveDuplicates();
  }

  @Test
  void testMaxSpeedAtPointIsValid() {
    for (var point : this.pointProvider.getPoints()) {
      Assertions.assertThat(point.maxSpeed()).as(point.name()).isPositive();
      Assertions.assertThat(point.maxSpeed() % 5).as(point.name()).isZero();
    }
  }

  @Test
  void testAllPointNamesAreOnlyAssociatedOnce() {
    Assertions.assertThat(this.pointProvider.getPoints())
      .flatExtracting(SimRailPoint::pointNames)
      .doesNotHaveDuplicates();
  }

  @Test
  void testAssumeCorrectPlatformDefaultsToFalse() {
    Assertions.assertThat(this.pointProvider.getPoints())
      .filteredOn(SimRailPoint::assumeCorrectPlatform)
      .hasSize(5);
  }

  @Test
  void testPositionOfStationIsInBoundingBox() {
    var allowedPoints = Set.of(
      "Łódź Olechów Łoa",
      "Bydgoszcz Wschód Towarowa"
    );
    for (var point : this.pointProvider.getPoints()) {
      if (!allowedPoints.contains(point.name())) {
        var position = point.position();
        var geoPoint = GeoUtil.GEOMETRY_FACTORY.createPoint(new Coordinate(position.longitude(), position.latitude()));
        Assertions.assertThat(point.boundingBox().contains(geoPoint))
          .as("pos of point not in bb: %s", point.name())
          .isTrue();
      }
    }
  }

  @Test
  void testFindPointByInternalId() {
    var point = this.pointProvider.findPointByIntId(UUID.fromString("9474d33a-1f42-4e1e-8bf8-84258e4e3dfa"));
    Assertions.assertThat(point).map(SimRailPoint::name).hasValue("Katowice");
  }

  @Test
  void testFindPointByName() {
    var point = this.pointProvider.findPointByName("Warszawa Wschodnia");
    Assertions.assertThat(point).map(SimRailPoint::name).hasValue("Warszawa Wschodnia");
  }

  @Test
  void testFindPointByAlternativeName() {
    var point = this.pointProvider.findPointByName("Warszawa Wsch. R.58");
    Assertions.assertThat(point).map(SimRailPoint::name).hasValue("Warszawa Wschodnia");
  }

  @Test
  void testFindPointByPositionInBoundingBox() {
    var point = this.pointProvider.findPointWherePosInBounds(20.9989804, 52.2277704);
    Assertions.assertThat(point).map(SimRailPoint::name).hasValue("Warszawa Centralna");
  }

  @Test
  void testFindPointByPositionOutsideOfAllBoundingBoxes() {
    var point = this.pointProvider.findPointWherePosInBounds(0, 0);
    Assertions.assertThat(point).isEmpty();
  }

  @Tag("live")
  @ParameterizedTest
  @MethodSource("tools.simrail.backend.common.TimetableHolder#liveTestServerCodes")
  void testAllTimetableEntriesHaveAPointMapping(String serverCode) throws IOException {
    var missingPoints = new HashSet<String>();
    var trainRuns = TimetableHolder.getServerTimetable(serverCode);
    for (var trainRun : trainRuns) {
      for (var timetableEntry : trainRun.get("timetable")) {
        var pointName = timetableEntry.get("nameOfPoint").asString();
        if (this.pointProvider.findPointByName(pointName).isEmpty()) {
          missingPoints.add(pointName);
        }
      }
    }

    // remove all points that are known to be missing
    var knownMissingPoints = new ClassPathResource("missing_points.txt")
      .getContentAsString(StandardCharsets.UTF_8)
      .lines()
      .toList();
    knownMissingPoints.forEach(missingPoints::remove);
    Assertions.assertThat(missingPoints).as("unexpected missing points").isEmpty();
  }

  @Test
  @Tag("live")
  void testAllPointMappingsHaveAValidMaxSpeed() {
    var speedLimitsPerPoint = new HashMap<UUID, Integer>();
    var trainRuns = TimetableHolder.getDefaultServerTimetable();
    for (var trainRun : trainRuns) {
      for (var timetableEntry : trainRun.get("timetable")) {
        var maxSpeed = timetableEntry.get("maxSpeed").asInt();
        var pointName = timetableEntry.get("nameOfPoint").asString();
        this.pointProvider
          .findPointByName(pointName)
          .ifPresent(point -> speedLimitsPerPoint.merge(point.id(), maxSpeed, Math::max));
      }
    }

    for (var entry : speedLimitsPerPoint.entrySet()) {
      var point = this.pointProvider.findPointByIntId(entry.getKey()).orElseThrow();
      Assertions.assertThat(point.maxSpeed()).as("max speed of %s", point.id()).isEqualTo(entry.getValue());
    }
  }

  @Test
  @Tag("live")
  void testAllOsmNodesActuallyExist() throws Exception {
    try (var httpClient = HttpClient.newHttpClient()) {
      var osmNodeIdBatches = this.pointProvider.getPoints().stream()
        .map(SimRailPoint::osmNodeId)
        .gather(Gatherers.windowFixed(100))
        .toList();
      for (var osmNodeIdBatch : osmNodeIdBatches) {
        var osmNodeIdsJoined = osmNodeIdBatch.stream().map(String::valueOf).collect(Collectors.joining(","));
        var requestUri = UriComponentsBuilder.fromUriString("https://api.openstreetmap.org/api/0.6/nodes")
          .queryParam("nodes", osmNodeIdsJoined)
          .build()
          .toUri();
        var request = HttpRequest.newBuilder(requestUri)
          .GET()
          .timeout(Duration.ofSeconds(30))
          .version(HttpClient.Version.HTTP_2)
          .header("Accept", "application/json")
          .header("User-Agent", "gh.com/simrailtools/backend tests")
          .build();
        var response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Assertions.assertThat(response.statusCode()).isEqualTo(200);

        var resolvedNodeIds = new HashSet<Long>();
        for (var element : this.jsonMapper.readTree(response.body()).get("elements")) {
          resolvedNodeIds.add(element.get("id").asLong());
        }

        Assertions.assertThat(resolvedNodeIds).as("points with invalid osm node ids").containsAll(osmNodeIdBatch);
      }
    }
  }

  @Tag("live")
  @ParameterizedTest
  @MethodSource("tools.simrail.backend.common.TimetableHolder#liveTestServerCodes")
  void testAllDispatchPostsHaveAnAssociatedPoint(String serverCode) throws Exception {
    try (var httpClient = HttpClient.newHttpClient()) {
      var requestUri = UriComponentsBuilder.fromUriString("https://panel.simrail.eu:8084/stations-open")
        .queryParam("serverCode", serverCode)
        .build()
        .toUri();
      var request = HttpRequest.newBuilder(requestUri)
        .GET()
        .timeout(Duration.ofSeconds(30))
        .version(HttpClient.Version.HTTP_2)
        .header("Accept", "application/json")
        .build();
      var response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      Assertions.assertThat(response.statusCode()).isEqualTo(200);

      var posts = this.jsonMapper.readTree(response.body()).get("data");
      for (var post : posts) {
        var name = post.get("Name").stringValue();
        var point = this.pointProvider.findPointByName(name);
        Assertions.assertThat(point).as("point for dispatch post %s", name).isPresent();
        Assertions.assertThat(point.get().prefix()).as("prefix of point %s", name).isNotNull();
      }
    }
  }
}
