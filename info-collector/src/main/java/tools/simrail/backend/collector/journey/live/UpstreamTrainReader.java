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

package tools.simrail.backend.collector.journey.live;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.collector.util.UserFactory;
import tools.simrail.backend.common.journey.JourneyIds;
import tools.simrail.backend.common.proto.EventBusProto;
import tools.simrail.backend.external.srpanel.SimRailPanelApiClient;
import tools.simrail.backend.external.srpanel.model.SimRailPanelTrain;
import tools.simrail.backend.external.srpanel.model.SimRailPanelTrainPosition;

/**
 * Reads the live train data of a server from the upstream api into the update holders of the trains. The full train
 * data contains everything, the position data only the frequently changing values, but is updated more often upstream.
 */
@Component
final class UpstreamTrainReader {

  // signals that show no speed restriction report a speed of 32767
  private static final int MAX_SIGNAL_SPEED = 500;

  private final SimRailPanelApiClient panelApiClient;

  @Autowired
  UpstreamTrainReader(@NonNull SimRailPanelApiClient panelApiClient) {
    this.panelApiClient = panelApiClient;
  }

  /**
   * Checks if the given response indicates that the requested data did not change since the last request.
   *
   * @param response the response to check.
   * @return true if the requested data did not change, false otherwise.
   */
  private static boolean isNotModified(@NonNull ResponseEntity<?> response) {
    return response.getStatusCode().isSameCodeAs(HttpStatus.NOT_MODIFIED);
  }

  /**
   * Rounds the given speed to the nearest integer, negative speeds are mapped to 0.
   *
   * @param speed the speed to round.
   * @return the given speed, rounded to the nearest non-negative integer.
   */
  private static int roundSpeed(double speed) {
    return Math.max(0, (int) Math.round(speed));
  }

  /**
   * Creates a geo position from the given coordinates.
   *
   * @param latitude  the latitude of the position, null if unknown.
   * @param longitude the longitude of the position, null if unknown.
   * @return a geo position from the given coordinates, null if any of the coordinates is unknown.
   */
  private static EventBusProto.@Nullable GeoPosition createPosition(
    @Nullable Double latitude,
    @Nullable Double longitude
  ) {
    if (latitude == null || longitude == null) {
      return null;
    }

    return EventBusProto.GeoPosition.newBuilder().setLatitude(latitude).setLongitude(longitude).build();
  }

  /**
   * Creates the info of the signal in front of the train from the given train data.
   *
   * @param data the detail data of the train.
   * @return the info of the signal in front of the train, null if the train has no signal in front of it.
   */
  private static EventBusProto.@Nullable SignalInfo createNextSignal(SimRailPanelTrain.@NonNull DetailData data) {
    var signalId = data.nextSignalId();
    var signalDistance = data.nextSignalDistance();
    if (signalId == null || signalDistance == null) {
      return null;
    }

    // the part after the @ is irrelevant for us (for example "Se_R@300,61117,6")
    var separatorIndex = signalId.indexOf('@');
    var signalName = separatorIndex == -1 ? signalId : signalId.substring(0, separatorIndex);

    // the distance is rounded to 10 meters, so that not every small movement results in an update
    var roundedDistance = (int) Math.round(signalDistance / 10.0) * 10;
    var signalInfo = EventBusProto.SignalInfo.newBuilder().setName(signalName).setDistanceMeters(roundedDistance);
    var maxSpeed = data.nextSignalSpeed();
    if (maxSpeed < MAX_SIGNAL_SPEED) {
      signalInfo.setMaxSpeedKmh(maxSpeed);
    }

    return signalInfo.build();
  }

  /**
   * Reads the full data of the active trains into the given state.
   *
   * @param server the server to read the trains of.
   * @param state  the train state of the server.
   * @return the run ids of all active trains, empty if the data did not change or is not available.
   */
  @NonNull Set<UUID> readTrains(@NonNull SimRailServerDescriptor server, @NonNull ServerTrainState state) {
    var response = this.panelApiClient.getTrains(server.code(), state.trainsEtag);
    state.trainsEtag = response.getHeaders().getETag();

    // the list can be empty if the server is down, in that case the trains are kept until they are listed again
    var body = isNotModified(response) ? null : response.getBody();
    var trains = body == null ? null : body.entries();
    if (trains == null || trains.isEmpty()) {
      return Set.of();
    }

    var activeRunIds = new HashSet<UUID>();
    for (var train : trains) {
      if (activeRunIds.add(train.runId())) {
        this.applyTrainData(server, state, train);
      }
    }

    return activeRunIds;
  }

  /**
   * Reads the positions of the active trains into the given state. Trains that are not known from the full train data
   * yet are ignored.
   *
   * @param server the server to read the train positions of.
   * @param state  the train state of the server.
   */
  void readTrainPositions(@NonNull SimRailServerDescriptor server, @NonNull ServerTrainState state) {
    var response = this.panelApiClient.getTrainPositions(server.code(), state.trainPositionsEtag);
    state.trainPositionsEtag = response.getHeaders().getETag();

    var body = isNotModified(response) ? null : response.getBody();
    var positions = body == null ? null : body.entries();
    if (positions == null) {
      return;
    }

    for (var position : positions) {
      this.applyPosition(state, position);
    }
  }

  /**
   * Applies the given full train data to the update holder of the train, creating the holder if the train is new.
   *
   * @param server the server the train is running on.
   * @param state  the train state of the server.
   * @param train  the full data of the train to apply.
   */
  private void applyTrainData(
    @NonNull SimRailServerDescriptor server,
    @NonNull ServerTrainState state,
    @NonNull SimRailPanelTrain train
  ) {
    var data = train.detailData();
    var holder = state.holdersByRunId.get(train.runId());
    if (holder == null) {
      var position = createPosition(data.positionLatitude(), data.positionLongitude());
      if (position == null) {
        // happens when the upstream api is broken, the train is ignored until it reports a position
        return;
      }

      holder = new TrainUpdateHolder(train.runId(), JourneyIds.journeyId(server.id(), train.runId()));
      holder.speed.updateValue(roundSpeed(data.currentSpeed()));
      holder.position.updateValue(position);
      state.holdersByRunId.put(train.runId(), holder);
    }

    // registered separately from the holder, as holders restored from the cache have no mapping yet
    state.runIdByTrainId.putIfAbsent(train.id(), train.runId());

    var driver = UserFactory.constructUser(
      EventBusProto.UserPlatform.STEAM, data.driverSteamId(),
      EventBusProto.UserPlatform.XBOX, data.driverXboxId());
    holder.driver.updateValue(driver);

    var nextSignal = createNextSignal(data);
    holder.nextSignal.updateValue(nextSignal);
    holder.nextSignalId.updateValue(nextSignal == null ? null : nextSignal.getName());
  }

  /**
   * Applies the given position data to the update holder of the train, if the train is already known.
   *
   * @param state    the train state of the server.
   * @param position the position data of the train to apply.
   */
  private void applyPosition(@NonNull ServerTrainState state, @NonNull SimRailPanelTrainPosition position) {
    var runId = state.runIdByTrainId.get(position.id());
    var holder = runId == null ? null : state.holdersByRunId.get(runId);
    if (holder != null) {
      holder.speed.updateValue(roundSpeed(position.currentSpeed()));
      holder.position.updateValue(createPosition(position.positionLatitude(), position.positionLongitude()));
    }
  }
}
