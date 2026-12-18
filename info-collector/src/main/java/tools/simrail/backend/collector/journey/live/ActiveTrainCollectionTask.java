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

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.simrail.backend.collector.journey.domain.PointChange;
import tools.simrail.backend.collector.server.PerServerTaskRunner;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.collector.server.SimRailServerService;
import tools.simrail.backend.collector.util.PerServerGauge;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.point.SimRailPointProvider;
import tools.simrail.backend.common.proto.EventBusProto;

/**
 * Collects the live data of the active trains on all servers. Changed trains are published to the journey cache and the
 * event bus, point and signal changes are recorded as realtime facts of the journeys.
 */
@Component
public final class ActiveTrainCollectionTask {

  private final SimRailServerService serverService;
  private final SimRailPointProvider pointProvider;
  private final UpstreamTrainReader trainReader;
  private final ServerTrainStateRegistry stateRegistry;
  private final JourneyRealtimeService realtimeService;
  private final JourneyFramePublisher framePublisher;
  private final DataCache<EventBusProto.JourneyUpdateFrame> journeyCache;
  private final PerServerGauge updatedJourneysGauge;
  private final Meter.MeterProvider<Timer> collectionDurationTimer;

  @Autowired
  ActiveTrainCollectionTask(
    @NonNull SimRailServerService serverService,
    @NonNull SimRailPointProvider pointProvider,
    @NonNull UpstreamTrainReader trainReader,
    @NonNull ServerTrainStateRegistry stateRegistry,
    @NonNull JourneyRealtimeService realtimeService,
    @NonNull JourneyFramePublisher framePublisher,
    @NonNull @Qualifier("journey_realtime_cache") DataCache<EventBusProto.JourneyUpdateFrame> journeyCache,
    @NonNull @Qualifier("active_journeys_updated") PerServerGauge updatedJourneysGauge,
    @Qualifier("active_journey_collect_duration") Meter.@NonNull MeterProvider<Timer> collectionDurationTimer
  ) {
    this.serverService = serverService;
    this.pointProvider = pointProvider;
    this.trainReader = trainReader;
    this.stateRegistry = stateRegistry;
    this.realtimeService = realtimeService;
    this.framePublisher = framePublisher;
    this.journeyCache = journeyCache;
    this.updatedJourneysGauge = updatedJourneysGauge;
    this.collectionDurationTimer = collectionDurationTimer;
  }

  /**
   * Creates a new frame builder for the journey of the given train, with the ids of the journey already set.
   *
   * @param server the server the train is running on.
   * @param holder the holder of the train to create the frame builder for.
   * @return a new frame builder for the journey of the given train.
   */
  private static EventBusProto.JourneyUpdateFrame.@NonNull Builder newFrameBuilder(
    @NonNull SimRailServerDescriptor server,
    @NonNull TrainUpdateHolder holder
  ) {
    var ids = EventBusProto.IdHolder.newBuilder()
      .setDataId(holder.journeyId.toString())
      .setServerId(server.id().toString())
      .setForeignId(holder.runIdString)
      .build();
    return EventBusProto.JourneyUpdateFrame.newBuilder().setIds(ids);
  }

  /**
   * Collects the live data of the active trains on all known servers in parallel.
   */
  @Scheduled(initialDelay = 5, fixedDelay = 2, timeUnit = TimeUnit.SECONDS, scheduler = "train_collect_scheduler")
  public void collectActiveTrains() throws InterruptedException {
    var servers = this.serverService.getServers();
    PerServerTaskRunner.runForEachServer(
      "active-train-collection",
      servers,
      Duration.ofSeconds(20),
      this::collectForServer);
  }

  /**
   * Collects the live data of the active trains on the given server.
   *
   * @param server the server to collect the active trains of.
   */
  public void collectForServer(@NonNull SimRailServerDescriptor server) {
    this.collectionDurationTimer.withTag("server_code", server.code()).record(() -> {
      var state = this.stateRegistry.forServer(server.id());
      var activeRunIds = this.trainReader.readTrains(server, state);
      this.trainReader.readTrainPositions(server, state);
      this.recordSeenJourneys(state);

      var updatedTrains = state.holdersByRunId.values().stream()
        .filter(holder -> holder.fieldGroup.consumeAnyDirty())
        .toList();
      updatedTrains.forEach(holder -> this.publishTrainUpdate(server, holder));

      // an empty list of active trains means that the data did not change or is unavailable, not that all trains left
      var removedJourneys = activeRunIds.isEmpty() ? 0 : this.removeInactiveJourneys(server, state, activeRunIds);
      var updatedJourneys = updatedTrains.size() + removedJourneys;
      if (updatedJourneys > 0) {
        this.updatedJourneysGauge.setValue(server, updatedJourneys);
      }
    });
  }

  /**
   * Marks the journeys of the trains as seen. This is retried until the journey is stored, as a train can be active
   * before its timetable was ingested.
   *
   * @param state the state of the trains on the current server.
   */
  private void recordSeenJourneys(@NonNull ServerTrainState state) {
    for (var holder : state.holdersByRunId.values()) {
      if (!holder.firstSeenRecorded) {
        holder.firstSeenRecorded = this.realtimeService.recordSeen(holder.journeyId);
      }
    }
  }

  /**
   * Publishes the changed data of the given train and records point and signal changes as realtime facts.
   *
   * @param server the server the train is running on.
   * @param holder the holder of the train to publish the update of.
   */
  private void publishTrainUpdate(@NonNull SimRailServerDescriptor server, @NonNull TrainUpdateHolder holder) {
    var previousFrame = this.journeyCache.findBySecondaryKey(holder.runIdString);
    var frameBuilder = previousFrame != null ? previousFrame.toBuilder() : newFrameBuilder(server, holder);
    var dataBuilder = frameBuilder.getJourneyData().toBuilder();

    var hasNewSignal = holder.nextSignalId.consumeDirty();
    var hasNewPosition = holder.position.consume(dataBuilder::setPosition);
    holder.speed.consume(dataBuilder::setSpeed);
    holder.driver.consume(driver -> {
      if (driver == null) {
        dataBuilder.clearDriver();
      } else {
        dataBuilder.setDriver(driver);
      }
    });
    holder.nextSignal.consume(signal -> {
      if (signal == null) {
        dataBuilder.clearNextSignal();
      } else {
        dataBuilder.setNextSignal(signal);
      }
    });

    var changedPoint = hasNewPosition && this.updateCurrentPoint(server, holder, dataBuilder);
    if (!changedPoint && hasNewSignal) {
      this.recordSignalChange(holder);
    }

    var frame = frameBuilder
      .setBaseData(JourneyFramePublisher.currentBaseData())
      .setJourneyData(dataBuilder.build())
      .build();
    this.framePublisher.publishUpdate(frame);
  }

  /**
   * Updates the current point of the journey based on the new position of the train. A change of the point is recorded
   * as departure from the previous point and arrival at the new point.
   *
   * @param server      the server the train is running on.
   * @param holder      the holder of the train whose position changed.
   * @param dataBuilder the builder of the journey data to update the current point in.
   * @return true if the point of the journey changed, false otherwise.
   */
  private boolean updateCurrentPoint(
    @NonNull SimRailServerDescriptor server,
    @NonNull TrainUpdateHolder holder,
    EventBusProto.JourneyData.@NonNull Builder dataBuilder
  ) {
    var position = holder.position.currentValue();
    var currentPoint = this.pointProvider
      .findPointWherePosInBounds(position.getLongitude(), position.getLatitude())
      .orElse(null);
    var currentPointId = currentPoint == null ? null : currentPoint.id().toString();
    var previousPointId = dataBuilder.hasCurrentPointId() ? dataBuilder.getCurrentPointId() : null;
    if (Objects.equals(previousPointId, currentPointId)) {
      return false;
    }

    if (currentPointId == null) {
      dataBuilder.clearCurrentPointId();
    } else {
      dataBuilder.setCurrentPointId(currentPointId);
    }

    var prevPointId = previousPointId == null ? null : UUID.fromString(previousPointId);
    var nextSignalId = dataBuilder.hasNextSignal() ? dataBuilder.getNextSignal().getName() : null;
    var currentServerTime = server.currentTime();
    var change = new PointChange(prevPointId, currentPoint, nextSignalId, currentServerTime);
    this.realtimeService.recordPointChange(holder.journeyId, change);
    return true;
  }

  /**
   * Records a change of the signal in front of the given train at the point where the train is located.
   *
   * @param holder the holder of the train whose next signal changed.
   */
  private void recordSignalChange(@NonNull TrainUpdateHolder holder) {
    var position = holder.position.currentValue();
    this.pointProvider
      .findPointWherePosInBounds(position.getLongitude(), position.getLatitude())
      .ifPresent(point -> this.realtimeService.recordSignalChange(
        holder.journeyId, point, holder.nextSignalId.currentValue()));
  }

  /**
   * Removes the journeys of the given server that are no longer active.
   *
   * @param server       the server to remove the inactive journeys of.
   * @param state        the state of the trains on the server.
   * @param activeRunIds the ids of the runs that are still active on the server.
   * @return the number of removed journeys.
   */
  private int removeInactiveJourneys(
    @NonNull SimRailServerDescriptor server,
    @NonNull ServerTrainState state,
    @NonNull Set<UUID> activeRunIds
  ) {
    var serverId = server.id();
    var serverIdString = serverId.toString();
    var activeRunIdStrings = activeRunIds.stream().map(UUID::toString).collect(Collectors.toSet());
    var removedJourneyIds = this.journeyCache.findBySecondaryKeyNotIn(activeRunIdStrings)
      .filter(frame -> frame.getIds().getServerId().equals(serverIdString))
      .map(frame -> UUID.fromString(frame.getIds().getDataId()))
      .collect(Collectors.toSet());

    state.retainActiveRuns(activeRunIds);
    if (!removedJourneyIds.isEmpty()) {
      this.realtimeService.recordRemovals(removedJourneyIds);
      removedJourneyIds.forEach(journeyId -> this.framePublisher.publishRemoval(serverId, journeyId));
    }

    return removedJourneyIds.size();
  }
}
