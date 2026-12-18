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

package tools.simrail.backend.external.srpanel.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Full information about a train that is driving on a server.
 *
 * @param id                     the unique identifier of the train. This is a mongo object identifier.
 * @param runId                  the id of the train run.
 * @param serverCode             the server code on which the train is running.
 * @param name                   the name of the train.
 * @param number                 the number of the train.
 * @param departureStationName   the station where the journey initially departs.
 * @param destinationStationName the station where the journey terminates.
 * @param vehicles               the vehicles of the train, the locomotive first, followed by the wagons (in order).
 * @param detailData             detailed information about the current train state.
 */
public record SimRailPanelTrain(
  @JsonProperty("id") String id,
  @JsonProperty("RunId") UUID runId,
  @JsonProperty("ServerCode") String serverCode,
  @JsonProperty("TrainName") String name,
  @JsonProperty("TrainNoLocal") String number,
  @JsonProperty("StartStation") String departureStationName,
  @JsonProperty("EndStation") String destinationStationName,
  @JsonProperty("Vehicles") List<String> vehicles,
  @JsonProperty("TrainData") DetailData detailData
) {

  /**
   * Detailed data about the train.
   *
   * @param driverSteamId      the steam id of the player that is controlling the train, possibly null.
   * @param driverXboxId       the xbox id of the player that is controlling the train, possibly null.
   * @param currentSpeed       the current speed of the train.
   * @param positionLatitude   the latitude of the train position. Can be null in rare cases.
   * @param positionLongitude  the longitude of the train position. Can be null in rare cases.
   * @param nextSignalId       the id of the signal in front of the train. Can be null if more than 5 km away.
   * @param nextSignalSpeed    the allowed maximum speed that is shown by the next signal.
   * @param nextSignalDistance the distance to the next signal. Can be null in rare cases.
   */
  public record DetailData(
    @JsonProperty("ControlledBySteamID") @Nullable String driverSteamId,
    @JsonProperty("ControlledByXboxID") @Nullable String driverXboxId,
    @JsonProperty("Velocity") double currentSpeed,
    @JsonProperty("Latititute") @Nullable Double positionLatitude,
    @JsonProperty("Longitute") @Nullable Double positionLongitude,
    @JsonProperty("SignalInFront") @Nullable String nextSignalId,
    @JsonProperty("SignalInFrontSpeed") short nextSignalSpeed,
    @JsonProperty("DistanceToSignalInFront") @Nullable Double nextSignalDistance
  ) {

  }
}
