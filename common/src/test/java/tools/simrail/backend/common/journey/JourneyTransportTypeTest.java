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

package tools.simrail.backend.common.journey;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.simrail.backend.common.TimetableHolder;

class JourneyTransportTypeTest {

  @Test
  void testKnownTrainTypesAreMapped() {
    Assertions.assertThat(JourneyTransportType.fromTrainType("EIJ"))
      .isEqualTo(JourneyTransportType.NATIONAL_EXPRESS_TRAIN);
    Assertions.assertThat(JourneyTransportType.fromTrainType("TMS"))
      .isEqualTo(JourneyTransportType.NATIONAL_CARGO_TRAIN);
    Assertions.assertThat(JourneyTransportType.fromTrainType("roj")).isEqualTo(JourneyTransportType.REGIONAL_TRAIN);
  }

  @Test
  void testUnknownTrainTypeIsRejected() {
    Assertions.assertThatIllegalArgumentException().isThrownBy(() -> JourneyTransportType.fromTrainType("XYZ"));
  }

  @Tag("live")
  @ParameterizedTest
  @MethodSource("tools.simrail.backend.common.TimetableHolder#liveTestServerCodes")
  void testAllTrainTypesHaveAMappedTransportType(String serverCode) {
    var trainRuns = TimetableHolder.getServerTimetable(serverCode);
    for (var trainRun : trainRuns) {
      for (var timetableEntry : trainRun.get("timetable")) {
        var trainType = timetableEntry.get("trainType").asString();
        Assertions.assertThatNoException()
          .as(trainType)
          .isThrownBy(() -> JourneyTransportType.fromTrainType(trainType));
      }
    }
  }
}
