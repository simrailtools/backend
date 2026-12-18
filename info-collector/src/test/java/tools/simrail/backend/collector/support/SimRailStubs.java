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

package tools.simrail.backend.collector.support;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ClassPathResource;

/**
 * Stubs for the responses of the SimRail apis.
 */
public final class SimRailStubs {

  private SimRailStubs() {
    throw new UnsupportedOperationException();
  }

  /**
   * Reads the given test resource as string.
   */
  public static String readResource(String path) {
    try {
      return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  /**
   * Stubs the timetable of all servers with the given response body (a json array of train runs).
   */
  public static void stubTimetable(WireMockServer mock, String body) {
    mock.stubFor(WireMock.get(WireMock.urlPathMatching(".*/getAllTimetables")).willReturn(WireMock.okJson(body)));
  }

  /**
   * Stubs the full train data and the train positions of all servers with the given trains.
   */
  public static void stubTrains(WireMockServer mock, List<TestTrain> trains) {
    var trainData = trains.stream().map(TestTrain::trainJson).collect(Collectors.joining(","));
    var positionData = trains.stream().map(TestTrain::positionJson).collect(Collectors.joining(","));
    mock.stubFor(WireMock.get(WireMock.urlPathMatching(".*/trains-open"))
      .willReturn(WireMock.okJson(wrapResponse(trains.size(), trainData))));
    mock.stubFor(WireMock.get(WireMock.urlPathMatching(".*/train-positions-open"))
      .willReturn(WireMock.okJson(wrapResponse(trains.size(), positionData))));
  }

  private static String wrapResponse(int count, String entries) {
    return """
      {"result": true, "count": %d, "description": "Ok", "data": [%s]}
      """.formatted(count, entries);
  }

  private static String jsonString(@Nullable String value) {
    return value == null ? "null" : '"' + value + '"';
  }

  /**
   * A train that is active on a server.
   *
   * @param id        the upstream object id of the train.
   * @param runId     the id of the train run.
   * @param latitude  the latitude of the train position.
   * @param longitude the longitude of the train position.
   * @param signalId  the id of the signal in front of the train, null if none.
   * @param vehicles  the vehicle strings of the train.
   */
  public record TestTrain(
    String id,
    UUID runId,
    double latitude,
    double longitude,
    @Nullable String signalId,
    List<String> vehicles
  ) {

    /**
     * Returns a copy of this train at the given position, in front of the given signal.
     */
    public TestTrain at(double latitude, double longitude, @Nullable String signalId) {
      return new TestTrain(this.id, this.runId, latitude, longitude, signalId, this.vehicles);
    }

    private String trainJson() {
      var vehicleArray = this.vehicles.stream().map(SimRailStubs::jsonString).collect(Collectors.joining(","));
      var signalDistance = this.signalId == null ? "null" : "123.4";
      return """
        {
          "id": "%s", "RunId": "%s", "TrainNoLocal": "3601", "TrainName": "EIE - EIC", "ServerCode": "test",
          "StartStation": "Przemyśl Główny", "EndStation": "Wrocław Główny", "Vehicles": [%s],
          "TrainData": {
            "ControlledBySteamID": null, "ControlledByXboxID": null, "Latititute": %s, "Longitute": %s,
            "Velocity": 80.4, "SignalInFront": %s, "DistanceToSignalInFront": %s, "SignalInFrontSpeed": 32767
          }
        }
        """.formatted(
        this.id,
        this.runId,
        vehicleArray,
        this.latitude,
        this.longitude,
        jsonString(this.signalId == null ? null : this.signalId + "@1,2,3"),
        signalDistance);
    }

    private String positionJson() {
      return """
        {"id": "%s", "Latitude": %s, "Longitude": %s, "Velocity": 80.4}
        """.formatted(this.id, this.latitude, this.longitude);
    }
  }
}
