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

package tools.simrail.backend.collector.journey.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.simrail.backend.common.border.MapBorderPointProvider;
import tools.simrail.backend.common.journey.JourneyIds;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyTransport;
import tools.simrail.backend.common.point.SimRailPointProvider;
import tools.simrail.backend.external.sraws.model.SimRailAwsTrainRun;

/**
 * Builds the plan of a journey from the upstream timetable of a train run. This is pure logic without any side effects,
 * the result is written to the database by the timetable ingestion.
 */
@Component
public final class TimetableBuilder {

  private final SimRailPointProvider pointProvider;
  private final MapBorderPointProvider borderPointProvider;
  private final TimetableStopMerger stopMerger;

  @Autowired
  TimetableBuilder(
    @NonNull SimRailPointProvider pointProvider,
    @NonNull MapBorderPointProvider borderPointProvider
  ) {
    this.pointProvider = pointProvider;
    this.borderPointProvider = borderPointProvider;
    this.stopMerger = new TimetableStopMerger(pointProvider);
  }

  /**
   * Converts the drafts into the plan events and groups consecutive events with the same train identity into transport
   * segments. The journey enters the playable area at every event that is within the playable area while the event
   * before it was not (or at the first event, if it is within the playable area).
   *
   * @param drafts the event drafts to assemble into a plan.
   * @return the built plan.
   */
  private static @NonNull PlanContent convertDrafts(@NonNull List<EventDraft> drafts) {
    var events = new ArrayList<JourneyPlanEvent>(drafts.size());
    var transports = new ArrayList<JourneyTransport>();
    var segmentStart = drafts.getFirst();
    EventDraft previous = null;
    for (var draft : drafts) {
      if (previous != null && !draft.transport.equals(segmentStart.transport)) {
        transports.add(createSegment(transports.size(), segmentStart, previous));
        segmentStart = draft;
      }

      var entersPlayable = draft.inPlayableBorder && (previous == null || !previous.inPlayableBorder);
      events.add(draft.toPlanEvent(transports.size(), entersPlayable));
      previous = draft;
    }

    transports.add(createSegment(transports.size(), segmentStart, drafts.getLast()));
    return new PlanContent(List.copyOf(events), List.copyOf(transports));
  }

  /**
   * Creates a transport segment spanning from the given first to the given last event.
   *
   * @param segmentIndex the index of the segment.
   * @param firstEvent   the first event of the segment, providing the train identity of the segment.
   * @param lastEvent    the last event of the segment.
   * @return a transport segment based on the given parameters.
   */
  private static @NonNull JourneyTransport createSegment(
    int segmentIndex,
    @NonNull EventDraft firstEvent,
    @NonNull EventDraft lastEvent
  ) {
    var identity = firstEvent.transport;
    return new JourneyTransport(
      segmentIndex,
      identity.category(),
      identity.categoryExternal(),
      identity.number(),
      identity.type(),
      identity.line(),
      identity.label(),
      firstEvent.scheduledTime,
      lastEvent.scheduledTime);
  }

  /**
   * Builds the plan of the given train run. Runs whose timetable contains less than two events at known points have no
   * meaningful plan, for these an empty optional is returned.
   *
   * @param serverId the id of the server on which the train run takes place.
   * @param run      the upstream train run to build the plan of.
   * @return the plan of the given train run, empty if the run has no meaningful plan.
   */
  public @NonNull Optional<JourneyPlan> build(@NonNull UUID serverId, @NonNull SimRailAwsTrainRun run) {
    var timetable = run.timetable();
    if (timetable.isEmpty()) {
      return Optional.empty();
    }

    var trainName = TrainNameParser.parseTrainName(run.trainDisplayName());
    var stops = this.stopMerger.merge(timetable);
    var drafts = TimetableEventBuilder.buildEvents(this.pointProvider, this.borderPointProvider, trainName, stops);
    if (drafts.size() < 2) {
      return Optional.empty();
    }

    var content = convertDrafts(drafts);
    var events = content.events();
    var transports = content.transports();
    var firstPlayableTime = events.stream()
      .filter(JourneyPlanEvent::inPlayableBorder)
      .map(JourneyPlanEvent::scheduledTime)
      .findFirst()
      .orElse(null);

    var firstEntry = timetable.getFirst();
    var firstTimetableTime = Objects.requireNonNullElse(firstEntry.arrivalTime(), firstEntry.departureTime());
    var vehicleResolveKey = new VehicleResolveKey(serverId, firstEntry.trainNumber(), firstTimetableTime);

    var journeyId = JourneyIds.journeyId(serverId, run.runId());
    var timetableHash = TimetableHasher.hash(firstPlayableTime, events, transports);
    return Optional.of(new JourneyPlan(
      journeyId,
      serverId,
      run.runId(),
      events.getFirst().scheduledTime(),
      events.getLast().scheduledTime(),
      firstPlayableTime,
      events,
      transports,
      vehicleResolveKey,
      timetableHash));
  }

  /**
   * The converted content of a plan.
   *
   * @param events     the planned events.
   * @param transports the transport segments.
   */
  private record PlanContent(@NonNull List<JourneyPlanEvent> events, @NonNull List<JourneyTransport> transports) {

  }
}
