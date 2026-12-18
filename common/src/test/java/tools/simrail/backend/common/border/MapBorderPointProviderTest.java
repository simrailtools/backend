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

package tools.simrail.backend.common.border;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Set;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.Resource;
import tools.jackson.databind.json.JsonMapper;
import tools.simrail.backend.common.TimetableHolder;
import tools.simrail.backend.common.point.SimRailPointProvider;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, classes = {
  SimRailPointProvider.class,
  MapBorderPointProvider.class,
  JacksonAutoConfiguration.class,
})
class MapBorderPointProviderTest {

  @Autowired
  private SimRailPointProvider pointProvider;
  @Autowired
  private MapBorderPointProvider borderPointProvider;
  @Value("classpath:data/border_points.json")
  private Resource borderPointsResource;

  @Test
  void testAllBorderPointsWereLoaded() {
    Assertions.assertThat(this.borderPointProvider.borderPointsByName).hasSize(67);
  }

  @Test
  void testBorderPointNamesAreUnique() throws IOException {
    var pointNames = new ArrayList<String>();
    try (var stream = this.borderPointsResource.getInputStream()) {
      var borderPoints = JsonMapper.shared().readTree(stream);
      for (var borderPoint : borderPoints) {
        borderPoint.get("point_names").forEach(pointName -> pointNames.add(pointName.asString()));
      }
    }

    Assertions.assertThat(pointNames).doesNotHaveDuplicates();
  }

  @Test
  void testAllBorderPointsAreMappedUniquely() {
    for (var borderPointName : this.borderPointProvider.borderPointsByName.keySet()) {
      this.pointProvider.findPointByName(borderPointName).ifPresent(point -> {
        for (var pointName : point.pointNames()) {
          Assertions.assertThat(this.borderPointProvider.isMapBorderPoint(pointName)).as(pointName).isTrue();
        }
      });
    }
  }

  @Tag("live")
  @ParameterizedTest
  @MethodSource("tools.simrail.backend.common.TimetableHolder#liveTestServerCodes")
  void testAllTimetableEntriesHaveBorderPoints(String serverCode) {
    var trainRuns = TimetableHolder.getServerTimetable(serverCode);
    var ignoredLastPoints = Set.of(
      "Staszic" // dunno how a train can end here /shrug
    );
    for (var trainRun : trainRuns) {
      var timetable = trainRun.get("timetable");
      var trainRunId = trainRun.get("runId").asString();
      if (timetable.isEmpty()) {
        continue;
      }

      MapBorderPoint start = null;
      MapBorderPoint end = null;
      for (var index = 0; index < timetable.size(); index++) {
        var timetableEntry = timetable.get(index);
        var pointName = timetableEntry.get("nameOfPoint").asString();
        var borderPoint = this.borderPointProvider.findMapBorderPoint(pointName).orElse(null);
        if (borderPoint == null) {
          continue;
        }

        // check that the next point actually matches, otherwise continue (next point only matters for the start point)
        if (start == null) {
          var requiredNext = borderPoint.requiredNextPoints();
          if (requiredNext != null) {
            var nextEntry = timetable.get(index + 1);
            if (nextEntry == null || !requiredNext.contains(nextEntry.get("nameOfPoint").asString())) {
              continue;
            }
          }
        }

        // either use the current border point as the start or end for the journey
        if (start == null) {
          start = borderPoint;
        } else {
          end = borderPoint;
        }
      }

      // a start point must be present
      Assertions.assertThat(start).as(trainRunId).isNotNull();

      // an end point must be present, unless the end is a known last point in the timetable anyway
      var lastTimetableEntry = timetable.get(timetable.size() - 1);
      var lastPointName = lastTimetableEntry.get("nameOfPoint").asString();
      if (ignoredLastPoints.contains(lastPointName)) {
        Assertions.assertThat(start.pointNames()).as(trainRunId).doesNotContain(lastPointName);
      } else {
        Assertions.assertThat(end).as(trainRunId).isNotNull().isNotEqualTo(start);
      }
    }
  }
}
