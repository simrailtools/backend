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

import com.github.tomakehurst.wiremock.client.WireMock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import tools.simrail.backend.external.sraws.model.SimRailAwsTimetableEntry;
import tools.simrail.backend.external.support.ExternalApiClientTest;

class SimRailAwsApiClientTest extends ExternalApiClientTest {

  @Autowired
  private SimRailAwsApiClient client;

  @Test
  void serverTimeOffsetIsDecoded() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/api/getTimeZone"))
      .withQueryParam("serverCode", WireMock.equalTo("de1"))
      .willReturn(WireMock.okJson("1")));
    Assertions.assertThat(this.client.getServerTimeOffset("de1")).isEqualTo(1);
  }

  @Test
  void serverTimeIsReturnedWithDateHeader() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/api/getTime"))
      .withQueryParam("serverCode", WireMock.equalTo("de1"))
      .willReturn(WireMock.okJson("1797630298708").withHeader(HttpHeaders.DATE, "Fri, 18 Dec 2026 20:45:04 GMT")));

    var response = this.client.getServerTimeMillis("de1");
    Assertions.assertThat(response.getBody()).isEqualTo("1797630298708");
    Assertions.assertThat(response.getHeaders().getFirst(HttpHeaders.DATE)).isEqualTo("Fri, 18 Dec 2026 20:45:04 GMT");
  }

  @Test
  void trainRunsAreDecoded() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/api/getAllTimetables"))
      .withQueryParam("serverCode", WireMock.equalTo("de1"))
      .willReturn(WireMock.okJson(fixture("sraws/getAllTimetables.json"))));

    var runs = this.client.getTrainRuns("de1");
    Assertions.assertThat(runs).hasSize(2);

    var run = runs.getFirst();
    Assertions.assertThat(run.runId()).isEqualTo(UUID.fromString("3ab31463-d800-40dd-9194-af0b5e26da88"));
    Assertions.assertThat(run.trainNumber()).isEqualTo("1301");
    Assertions.assertThat(run.trainDisplayName()).isEqualTo("EIJ - EIP");
    Assertions.assertThat(run.trainNumberInternational()).isEmpty();
    Assertions.assertThat(run.continuationTrainNumber()).isEmpty();
    Assertions.assertThat(run.length()).isEqualTo(187);
    Assertions.assertThat(run.weight()).isEqualTo(445);
    Assertions.assertThat(run.tractionUnitName()).isEqualTo("ED250 (Pendolino)");
    Assertions.assertThat(run.timetable()).hasSize(34);

    var origin = run.timetable().getFirst();
    Assertions.assertThat(origin.pointId()).isEqualTo("4732");
    Assertions.assertThat(origin.pointName()).isEqualTo("Warszawa Grochów");
    Assertions.assertThat(origin.stopType()).isEqualTo(SimRailAwsTimetableEntry.StopType.NONE);
    Assertions.assertThat(origin.stopTrack()).isNull();
    Assertions.assertThat(origin.departureTime()).isEqualTo(LocalDateTime.of(2026, 12, 19, 3, 53, 0));

    var firstStop = run.timetable().stream()
      .filter(entry -> entry.stopType() == SimRailAwsTimetableEntry.StopType.PH)
      .findFirst()
      .orElseThrow();
    Assertions.assertThat(firstStop.pointName()).isEqualTo("Warszawa Wschodnia");
    Assertions.assertThat(firstStop.dispatchingPoint()).isEqualTo("Warszawa Wschodnia");
    Assertions.assertThat(firstStop.arrivalTime()).isEqualTo(LocalDateTime.of(2026, 12, 19, 3, 58, 0));
    Assertions.assertThat(firstStop.departureTime()).isEqualTo(LocalDateTime.of(2026, 12, 19, 4, 3, 0));
    Assertions.assertThat(firstStop.stopTrack()).isEqualTo(6);
    Assertions.assertThat(firstStop.stopPlatform()).isEqualTo("II");
    Assertions.assertThat(firstStop.stationCategory()).isEqualTo("A");
    Assertions.assertThat(firstStop.departureLine()).isEqualTo(2);
    Assertions.assertThat(firstStop.trainMaxAllowedSpeed()).isEqualTo(60);
    Assertions.assertThat(firstStop.pointMileage()).isEqualTo(4.254);
  }

  @Test
  void trainRunsOfSingleTrainAreRequested() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/api/getAllTimetables"))
      .withQueryParam("serverCode", WireMock.equalTo("de1"))
      .withQueryParam("train", WireMock.equalTo("1301"))
      .willReturn(WireMock.okJson("[]")));
    Assertions.assertThat(this.client.getTrainRuns("de1", "1301")).isEmpty();
  }
}
