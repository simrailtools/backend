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

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.common.border.MapBorderPoint;
import tools.simrail.backend.common.border.MapBorderPointProvider;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.journey.JourneyTransportType;
import tools.simrail.backend.common.point.SimRailPoint;
import tools.simrail.backend.common.point.SimRailPointProvider;
import tools.simrail.backend.common.util.RomanNumberConverter;
import tools.simrail.backend.external.sraws.model.SimRailAwsTimetableEntry;

/**
 * Builds the planned events of a single train run from its merged timetable stops. Each known point produces an arrival
 * (except the first stop) and a departure (except the last stop). Unknown points are skipped, but still influence
 * whether the journey is within the playable area of the map.
 */
final class TimetableEventBuilder {

  private static final Duration TECHNICAL_STOP_MIN_DURATION = Duration.ofMinutes(5);
  private static final Duration MIN_PASSENGER_STOP_DURATION = Duration.ofSeconds(30);

  private final List<TimetableStop> stops;
  private final TrainNameParser.Result trainName;
  private final SimRailPointProvider pointProvider;
  private final MapBorderPointProvider borderPointProvider;

  private final List<EventDraft> events = new ArrayList<>();
  private boolean inBorder;

  private TimetableEventBuilder(
    @NonNull SimRailPointProvider pointProvider,
    @NonNull MapBorderPointProvider borderPointProvider,
    TrainNameParser.@NonNull Result trainName,
    @NonNull List<TimetableStop> stops
  ) {
    this.stops = stops;
    this.trainName = trainName;
    this.pointProvider = pointProvider;
    this.borderPointProvider = borderPointProvider;
  }

  /**
   * Builds the planned events for the given timetable stops. The returned events have their final index assigned. The
   * returned list might contain less than two events if the timetable contains less than two known points.
   *
   * @param pointProvider       the provider for the points to resolve the stops.
   * @param borderPointProvider the provider for the points at the border of the playable area.
   * @param trainName           the parsed display name of the train.
   * @param stops               the merged timetable stops of the train run.
   * @return the planned events of the given timetable stops.
   */
  static @NonNull List<EventDraft> buildEvents(
    @NonNull SimRailPointProvider pointProvider,
    @NonNull MapBorderPointProvider borderPointProvider,
    TrainNameParser.@NonNull Result trainName,
    @NonNull List<TimetableStop> stops
  ) {
    var builder = new TimetableEventBuilder(pointProvider, borderPointProvider, trainName, stops);
    for (var index = 0; index < stops.size(); index++) {
      builder.addStop(index);
    }

    builder.dropInvalidEndEvents();
    builder.assignEventIndices();
    return builder.events;
  }

  /**
   * Maps the upstream stop type. Passenger stops without track and platform information are treated as no stop.
   *
   * @param stopType        the upstream stop type to map.
   * @param isPassengerStop if the stop is a passenger stop with track and platform information.
   * @return the mapped stop type.
   */
  private static @NonNull JourneyStopType mapStopType(
    SimRailAwsTimetableEntry.@NonNull StopType stopType,
    boolean isPassengerStop
  ) {
    if (isPassengerStop) {
      return JourneyStopType.PASSENGER;
    }

    return stopType == SimRailAwsTimetableEntry.StopType.PT ? JourneyStopType.TECHNICAL : JourneyStopType.NONE;
  }

  /**
   * Computes the time of an event based on the time of the previous event. The dates in the upstream timetable are
   * sometimes off by a day, therefore only the time of day difference to the previous event is used. A negative
   * difference means that the events are on different sides of midnight (for example 23:55 and 00:05).
   *
   * @param previousTime the time of the previous event, null if there is no previous event.
   * @param originalTime the time of the event from the upstream timetable.
   * @return the time of the event, continuing the timeline of the previous event.
   */
  private static @NonNull LocalDateTime continueTimeline(
    @Nullable LocalDateTime previousTime,
    @NonNull LocalDateTime originalTime
  ) {
    if (previousTime == null) {
      return originalTime;
    }

    var difference = Duration.between(previousTime.toLocalTime(), originalTime.toLocalTime());
    if (difference.isNegative()) {
      difference = difference.plusDays(1);
    }

    return previousTime.plus(difference);
  }

  /**
   * Adds the events for the stop at the given index and tracks whether the journey is within the playable area.
   *
   * @param stopIndex the index of the stop to add the events of.
   */
  private void addStop(int stopIndex) {
    var stop = this.stops.get(stopIndex);
    var wasInBorder = this.inBorder;
    var borderPoint = this.borderPointProvider.findMapBorderPoint(stop.pointName).orElse(null);
    if (borderPoint != null && !this.inBorder) {
      this.inBorder = this.movesIntoBorder(borderPoint, stopIndex);
    }

    // a border point that is reached from within the border is the point where the journey leaves the border. the
    // events at that point are still within the border, the following events are not
    var leavesBorderAfterStop = borderPoint != null && wasInBorder;
    var point = this.pointProvider.findPointByName(stop.pointName).orElse(null);
    if (point != null) {
      if (stopIndex != 0) {
        this.events.add(this.createEvent(point, stop, JourneyEventType.ARRIVAL));
      }

      if (stopIndex != this.stops.size() - 1) {
        this.events.add(this.createEvent(point, stop, JourneyEventType.DEPARTURE));
        this.applyOverlayRules();
      }
    }

    if (leavesBorderAfterStop) {
      this.inBorder = false;
    }
  }

  /**
   * Checks if the journey moves into the playable area at the given border point.
   *
   * @param borderPoint the border point at the stop.
   * @param stopIndex   the index of the stop at the border point.
   * @return true if the journey moves into the playable area at the given border point, false otherwise.
   */
  private boolean movesIntoBorder(@NonNull MapBorderPoint borderPoint, int stopIndex) {
    var requiredNextPoints = borderPoint.requiredNextPoints();
    if (requiredNextPoints == null) {
      return true;
    }

    var hasNextStop = stopIndex != this.stops.size() - 1;
    return hasNextStop && requiredNextPoints.contains(this.stops.get(stopIndex + 1).pointName);
  }

  /**
   * Creates the event of the given type for the given stop.
   *
   * @param point     the point of the stop.
   * @param stop      the timetable stop to create the event for.
   * @param eventType the type of the event to create.
   * @return the created event based on the given parameters.
   */
  private @NonNull EventDraft createEvent(
    @NonNull SimRailPoint point,
    @NonNull TimetableStop stop,
    @NonNull JourneyEventType eventType
  ) {
    var originalTime = eventType == JourneyEventType.ARRIVAL ? stop.arrivalTime : stop.departureTime;
    var previousTime = this.events.isEmpty() ? null : this.events.getLast().scheduledTime;
    var scheduledTime = continueTimeline(previousTime, originalTime);

    var isPassengerStop = stop.stopType == SimRailAwsTimetableEntry.StopType.PH
      && stop.track != null
      && stop.platform != null;
    var stopType = mapStopType(stop.stopType, isPassengerStop);
    var track = isPassengerStop ? stop.track : null;
    var platform = isPassengerStop ? RomanNumberConverter.decodeRomanNumber(stop.platform) : null;

    return new EventDraft(
      point.id(),
      eventType,
      scheduledTime,
      stopType,
      track,
      platform,
      this.transportIdentity(stop),
      stop.maxSpeed,
      this.inBorder);
  }

  /**
   * Gets the identity of the transport that serves the given stop.
   *
   * @param stop the stop to get the transport identity of.
   * @return the identity of the transport that serves the given stop.
   */
  private @NonNull TransportIdentity transportIdentity(@NonNull TimetableStop stop) {
    var externalCategory = this.trainName.category();
    if (stop.trainType.equals(externalCategory)) {
      externalCategory = null;
    }

    return new TransportIdentity(
      stop.trainType,
      externalCategory,
      stop.trainNumber,
      JourneyTransportType.fromTrainType(stop.trainType),
      this.trainName.line(),
      this.trainName.label());
  }

  /**
   * Adjusts the stop type and time of the arrival and departure at the point of the departure that was just added.
   */
  private void applyOverlayRules() {
    if (this.events.size() < 2) {
      return;
    }

    var departure = this.events.getLast();
    var arrival = this.events.get(this.events.size() - 2);
    var overlay = Duration.between(arrival.scheduledTime, departure.scheduledTime)
      .abs()
      .truncatedTo(ChronoUnit.SECONDS);
    if (departure.stopType == JourneyStopType.NONE && overlay.compareTo(TECHNICAL_STOP_MIN_DURATION) >= 0) {
      // staying at a point for a long time is a stop, not a drive-through
      arrival.stopType = JourneyStopType.TECHNICAL;
      departure.stopType = JourneyStopType.TECHNICAL;
    } else if (departure.stopType == JourneyStopType.PASSENGER && overlay.isZero()) {
      // passenger stop, but no overlay time scheduled - add a bit of time for the stop
      departure.scheduledTime = departure.scheduledTime.plus(MIN_PASSENGER_STOP_DURATION);
    } else if (overlay.isZero()) {
      // a stop without any time at the point is no stop
      arrival.stopType = JourneyStopType.NONE;
      departure.stopType = JourneyStopType.NONE;
    }
  }

  /**
   * Journeys can only depart from their first point and only arrive at their last point. Events at the ends that do not
   * fit can exist if the first or last timetable entry is at an unknown point.
   */
  private void dropInvalidEndEvents() {
    if (!this.events.isEmpty() && this.events.getFirst().eventType == JourneyEventType.ARRIVAL) {
      var removed = this.events.removeFirst();
      if (removed.stopType == JourneyStopType.TECHNICAL && !this.events.isEmpty()) {
        this.events.getFirst().stopType = JourneyStopType.NONE;
      }
    }

    if (!this.events.isEmpty() && this.events.getLast().eventType == JourneyEventType.DEPARTURE) {
      var removed = this.events.removeLast();
      if (removed.stopType == JourneyStopType.TECHNICAL && !this.events.isEmpty()) {
        this.events.getLast().stopType = JourneyStopType.NONE;
      }
    }
  }

  /**
   * Assigns the event indices: the first event gets 0, an arrival at list position n gets n * 100 and the departure
   * after it gets the index of the arrival + 1. The gaps leave room for events that are added while the journey runs.
   */
  private void assignEventIndices() {
    for (var position = 0; position < this.events.size(); position++) {
      var event = this.events.get(position);
      if (position == 0) {
        event.eventIndex = 0;
      } else {
        event.eventIndex = switch (event.eventType) {
          case ARRIVAL -> position * 100;
          case DEPARTURE -> (position - 1) * 100 + 1;
        };
      }
    }
  }
}
