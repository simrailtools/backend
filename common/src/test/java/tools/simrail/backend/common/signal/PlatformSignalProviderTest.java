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

package tools.simrail.backend.common.signal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import tools.jackson.databind.json.JsonMapper;
import tools.simrail.backend.common.TimetableHolder;
import tools.simrail.backend.common.point.SimRailPointProvider;
import tools.simrail.backend.common.util.RomanNumberConverter;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, classes = {
  SimRailPointProvider.class,
  PlatformSignalProvider.class,
  JacksonAutoConfiguration.class,
})
class PlatformSignalProviderTest {

  @Autowired
  private SimRailPointProvider pointProvider;
  @Autowired
  private PlatformSignalProvider signalProvider;
  @Value("classpath:data/signals.json")
  private Resource signalsResource;

  static Stream<Arguments> signalPointSource() {
    return Stream.of(
      Arguments.of(UUID.fromString("27f5db2c-07a1-4c23-aaa5-dff759f687ba"), "Kz_G6"),
      Arguments.of(UUID.fromString("8c58048c-e3f9-4faf-8f1f-5ecf3e978e54"), "WSD_J20"),
      Arguments.of(UUID.fromString("8c58048c-e3f9-4faf-8f1f-5ecf3e978e54"), "WSD_J23"),
      Arguments.of(UUID.fromString("6840caa1-ef46-4cc4-93fb-0f26abf7c7d9"), "Zw_G2"),
      Arguments.of(UUID.fromString("a50dcebe-76b0-43d4-840e-6a8475c9756d"), "SG_N2")
    );
  }

  @Test
  void testAllSignalMappingsWereLoaded() {
    var signalCount = this.signalProvider.signalsByPointAndId.values().stream().mapToInt(Map::size).sum();
    Assertions.assertThat(signalCount).isEqualTo(1027);
  }

  @Test
  void testAllSignalNamesAreUnique() throws IOException {
    var seenSignalIdsByPoint = new HashMap<String, Set<String>>();
    try (var stream = this.signalsResource.getInputStream()) {
      var signals = JsonMapper.shared().readTree(stream);
      for (var signal : signals) {
        var signalId = signal.get("id").asString();
        var pointId = signal.get("point_id").asString();
        Assertions.assertThat(signalId).isNotBlank();
        Assertions.assertThat(pointId).isNotBlank();

        var seenSignalIds = seenSignalIdsByPoint.computeIfAbsent(pointId, _ -> new HashSet<>());
        Assertions.assertThat(seenSignalIds.add(signalId)).as("duplicate signal %s", signalId).isTrue();
        Assertions.assertThat(signal.get("track").asInt()).as(signalId).isPositive();
        Assertions.assertThat(signal.get("platform").asInt()).as(signalId).isPositive();
      }
    }
  }

  @ParameterizedTest
  @MethodSource("signalPointSource")
  void testFindSignal(UUID pointId, String signalId) {
    Assertions.assertThat(this.signalProvider.findSignalInfo(pointId, signalId)).isPresent();
  }

  @Test
  void testFindSignalsByUnknownPoint() {
    Assertions.assertThat(this.signalProvider.findSignalsByPoint(UUID.randomUUID())).isEmpty();
  }

  @Tag("live")
  @ParameterizedTest
  @MethodSource("tools.simrail.backend.common.TimetableHolder#liveTestServerCodes")
  void testAllScheduledPlatformsHaveASignalMapping(String serverCode) throws IOException {
    var validateMultiSignalPlatforms = serverCode.equals("de1");
    var invalidPoints = Set.of(
      "Mąkołowiec" // junction
    );
    var pointsWithMultipleSignalsForSameTrack = Set.of(
      "Żyrardów" // Track 1 Platform 1 can be reached from 3 signals
    );

    var missingPoints = new HashSet<String>();
    var trainRuns = TimetableHolder.getServerTimetable(serverCode);
    for (var trainRun : trainRuns) {
      for (var timetableEntry : trainRun.get("timetable")) {
        var stopType = timetableEntry.get("stopType").asString();
        var pointName = timetableEntry.get("nameOfPoint").asString();
        var platformString = timetableEntry.get("platform").stringValue(null);
        if (!stopType.equals("CommercialStop")
          || platformString == null
          || missingPoints.contains(pointName)
          || invalidPoints.contains(pointName)) {
          continue;
        }

        // get the point associated with the stop
        var point = this.pointProvider.findPointByName(pointName);
        Assertions.assertThat(point).as("point %s", pointName).isPresent();

        // get the track information of the stop and the signal info for the point
        var track = timetableEntry.get("track").asInt();
        var platform = RomanNumberConverter.decodeRomanNumber(platformString);
        var signalsOfPoint = this.signalProvider.signalsByPointAndId.get(point.get().id());
        if (signalsOfPoint == null) {
          missingPoints.add(pointName);
          continue;
        }

        // find the signal info for the track and validate it's present
        var matchingSignals = signalsOfPoint.values().stream()
          .filter(signal -> signal.track() == track && signal.platform() == platform)
          .toList();
        if (pointsWithMultipleSignalsForSameTrack.contains(pointName)) {
          if (validateMultiSignalPlatforms) {
            Assertions.assertThat(matchingSignals).as(pointName).isNotEmpty();
          }
        } else {
          Assertions.assertThat(matchingSignals)
            .as("Bad mapping for %s [P: %s, T: %s]", pointName, platform, track)
            .hasSizeLessThanOrEqualTo(2);
        }
      }
    }

    var knownMissingMappings = new ClassPathResource("missing_signal_mappings.txt")
      .getContentAsString(StandardCharsets.UTF_8)
      .lines()
      .toList();
    knownMissingMappings.forEach(missingPoints::remove);
    Assertions.assertThat(missingPoints).as("unexpected stations without platform signal info").isEmpty();
  }
}
