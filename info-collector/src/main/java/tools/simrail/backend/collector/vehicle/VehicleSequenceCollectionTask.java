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

package tools.simrail.backend.collector.vehicle;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.simrail.backend.collector.server.PerServerTaskRunner;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.collector.server.SimRailServerService;
import tools.simrail.backend.common.journey.JourneyIds;
import tools.simrail.backend.common.railcar.RailcarProvider;
import tools.simrail.backend.external.srpanel.SimRailPanelApiClient;
import tools.simrail.backend.external.srpanel.model.SimRailPanelTrain;

/**
 * Collects the actual vehicle sequences of the active journeys. The predicted sequences are inserted by the timetable
 * ingestion, this task only replaces sequences that are not yet confirmed by the live data.
 */
@Component
public final class VehicleSequenceCollectionTask {

  private final SimRailServerService serverService;
  private final SimRailPanelApiClient panelApiClient;
  private final VehicleSequenceRepository sequenceRepository;
  private final VehicleParser vehicleParser;
  private final Meter.MeterProvider<Timer> collectionDurationTimer;

  @Autowired
  VehicleSequenceCollectionTask(
    @NonNull SimRailServerService serverService,
    @NonNull SimRailPanelApiClient panelApiClient,
    @NonNull VehicleSequenceRepository sequenceRepository,
    @NonNull RailcarProvider railcarProvider,
    @Qualifier("actual_vc_collect_duration") Meter.@NonNull MeterProvider<Timer> collectionDurationTimer
  ) {
    this.serverService = serverService;
    this.panelApiClient = panelApiClient;
    this.sequenceRepository = sequenceRepository;
    this.vehicleParser = new VehicleParser(railcarProvider);
    this.collectionDurationTimer = collectionDurationTimer;
  }

  /**
   * Collects the actual vehicle sequences of the active journeys on all known servers.
   */
  @Scheduled(initialDelay = 1, fixedDelay = 5, timeUnit = TimeUnit.MINUTES, scheduler = "vehicle_collect_scheduler")
  public void collectVehicleSequences() throws InterruptedException {
    var servers = this.serverService.getServers();
    PerServerTaskRunner.runForEachServer("vehicle-collection", servers, Duration.ofMinutes(2), this::collectForServer);
  }

  /**
   * Collects the actual vehicle sequences of the active journeys on the given server.
   *
   * @param server the server to collect the vehicle sequences of.
   */
  public void collectForServer(@NonNull SimRailServerDescriptor server) {
    this.collectionDurationTimer.withTag("server_code", server.code()).record(() -> {
      var response = this.panelApiClient.getTrains(server.code(), null).getBody();
      var trains = response == null ? null : response.entries();
      if (trains != null && !trains.isEmpty()) {
        this.confirmSequences(server, trains);
      }
    });
  }

  /**
   * Confirms the vehicle sequences of the given trains whose journeys have no confirmed sequence yet.
   *
   * @param server the server the given trains are running on.
   * @param trains the active trains on the given server.
   */
  private void confirmSequences(@NonNull SimRailServerDescriptor server, @NonNull List<SimRailPanelTrain> trains) {
    Map<UUID, SimRailPanelTrain> trainsByJourneyId = trains.stream().collect(Collectors.toMap(
      train -> JourneyIds.journeyId(server.id(), train.runId()),
      Function.identity(),
      (left, _) -> left));
    var unconfirmedJourneyIds = this.sequenceRepository.findUnconfirmedJourneyIds(trainsByJourneyId.keySet());
    for (var journeyId : unconfirmedJourneyIds) {
      var train = trainsByJourneyId.get(journeyId);
      var vehicles = this.vehicleParser.parseVehicles(train.vehicles());
      this.sequenceRepository.confirmSequence(journeyId, vehicles);
    }
  }
}
