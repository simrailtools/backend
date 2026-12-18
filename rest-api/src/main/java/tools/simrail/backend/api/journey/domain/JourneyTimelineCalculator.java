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

package tools.simrail.backend.api.journey.domain;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.common.journey.JourneyEventActual;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyTimeType;

/**
 * Derives the realtime state (realtime time, cancellation, realtime track and platform) of the events of a journey from
 * its planned events, its confirmed events (actuals) and its overall status. Only facts are stored in the database,
 * everything this class computes is recalculated on every read.
 */
public final class JourneyTimelineCalculator {

  private static final Duration PASS_THROUGH_TIME = Duration.ofSeconds(30);
  private static final Duration DRIVE_TIME_REDUCTION = Duration.ofSeconds(30);
  private static final Duration MIN_PASSENGER_STOP_TIME = Duration.ofMinutes(1);

  private static final Comparator<JourneyPlanEvent> BY_EVENT_INDEX =
    Comparator.comparingInt(JourneyPlanEvent::eventIndex);

  private JourneyTimelineCalculator() {
    throw new UnsupportedOperationException();
  }

  /**
   * Calculates the realtime state of the given planned events.
   *
   * @param events  the planned events of the journey, in any order.
   * @param actuals the confirmed events of the journey, in any order.
   * @param status  the overall status of the journey.
   * @return the events with their realtime state, ordered by their event index.
   */
  public static @NonNull List<JourneyTimelineEvent> calculate(
    @NonNull List<JourneyPlanEvent> events,
    @NonNull List<JourneyEventActual> actuals,
    @NonNull JourneyStatus status
  ) {
    var actualsByIndex = actuals.stream().collect(Collectors.toMap(
      JourneyEventActual::eventIndex,
      Function.identity(),
      (first, _) -> first));
    var lastConfirmedIndex = findLastConfirmedIndex(actuals);

    var predicting = false;
    var timeline = new ArrayList<JourneyTimelineEvent>(events.size());
    for (var event : events.stream().sorted(BY_EVENT_INDEX).toList()) {
      var actual = actualsByIndex.get(event.eventIndex());
      var previous = timeline.isEmpty() ? null : timeline.getLast();
      var cancelled = isCancelled(event.eventIndex(), actual != null, lastConfirmedIndex, status);

      LocalDateTime realtimeTime;
      JourneyTimeType realtimeTimeType;
      if (actual != null) {
        // realtime information known
        realtimeTime = actual.actualTime();
        realtimeTimeType = JourneyTimeType.REAL;
        predicting = true;
      } else if (predicting && !cancelled && previous != null) {
        // predict the time information
        var predictedTime = predictTime(previous, event);
        realtimeTime = roundToMinute(predictedTime);
        realtimeTimeType = JourneyTimeType.PREDICTION;
        predicting = !predictedTime.isEqual(event.scheduledTime());
      } else {
        // scheduled time information
        realtimeTime = event.scheduledTime();
        realtimeTimeType = JourneyTimeType.SCHEDULE;
      }

      var stopInfo = findRealtimeStopInfo(event, actual, previous, actualsByIndex);
      var realtimeTrack = stopInfo == null ? null : stopInfo.realtimeTrack();
      var realtimePlatform = stopInfo == null ? null : stopInfo.realtimePlatform();
      timeline.add(new JourneyTimelineEvent(
        event,
        realtimeTime,
        realtimeTimeType,
        cancelled,
        realtimeTrack,
        realtimePlatform));
    }

    return timeline;
  }

  /**
   * Decides if an event is canceled.
   *
   * @param eventIndex         the index of the event.
   * @param confirmed          if the event was confirmed (an actual exists for it).
   * @param lastConfirmedIndex the highest index of all confirmed events of the journey, null if none was confirmed.
   * @param status             the overall status of the journey.
   * @return true if the event is canceled, false otherwise.
   */
  public static boolean isCancelled(
    int eventIndex,
    boolean confirmed,
    @Nullable Integer lastConfirmedIndex,
    @NonNull JourneyStatus status
  ) {
    if (status.cancelled()) {
      return true;
    }
    if (confirmed || lastConfirmedIndex == null) {
      return false;
    }
    return eventIndex < lastConfirmedIndex || status.removed();
  }

  /**
   * Rounds the given time to the nearest full minute: :00 to :29 are rounded down, :30 to :59 are rounded up.
   *
   * @param time the time to round.
   * @return the given time rounded to the nearest full minute.
   */
  static @NonNull LocalDateTime roundToMinute(@NonNull LocalDateTime time) {
    var truncatedToSeconds = time.truncatedTo(ChronoUnit.SECONDS);
    var truncatedToMinutes = time.truncatedTo(ChronoUnit.MINUTES);
    return truncatedToSeconds.getSecond() >= 30 ? truncatedToMinutes.plusMinutes(1) : truncatedToMinutes;
  }

  /**
   * Finds the highest event index of the given actuals.
   *
   * @param actuals the actuals of a journey.
   * @return the highest index of the given actuals, null if no actuals were given.
   */
  private static @Nullable Integer findLastConfirmedIndex(@NonNull Collection<JourneyEventActual> actuals) {
    return actuals.stream().map(JourneyEventActual::eventIndex).max(Integer::compare).orElse(null);
  }

  /**
   * Finds the actual that holds the realtime track and platform of the given event. That is either the actual of the
   * event itself or, for departures, the actual of the confirmed arrival at the same point directly before.
   *
   * @param event          the event to find the realtime stop information of.
   * @param actual         the actual of the event, null if the event was not confirmed.
   * @param previous       the event directly before the given event, null if the given event is the first one.
   * @param actualsByIndex all actuals of the journey by their event index.
   * @return the actual holding the realtime track and platform of the event, null if none is known.
   */
  private static @Nullable JourneyEventActual findRealtimeStopInfo(
    @NonNull JourneyPlanEvent event,
    @Nullable JourneyEventActual actual,
    @Nullable JourneyTimelineEvent previous,
    @NonNull Map<Integer, JourneyEventActual> actualsByIndex
  ) {
    if (actual != null && actual.realtimeTrack() != null) {
      return actual;
    }

    if (previous == null || event.eventType() != JourneyEventType.DEPARTURE) {
      return null;
    }

    var arrival = previous.plan();
    var arrivalAtSamePoint = arrival.eventType() == JourneyEventType.ARRIVAL
      && arrival.pointId().equals(event.pointId());
    return arrivalAtSamePoint ? actualsByIndex.get(arrival.eventIndex()) : null;
  }

  /**
   * Predicts the time of the given event based on the realtime time of the event directly before it.
   *
   * @param previous the event directly before the event to predict, either confirmed or predicted.
   * @param event    the event to predict the time of.
   * @return the predicted time of the event, not rounded.
   */
  private static @NonNull LocalDateTime predictTime(
    @NonNull JourneyTimelineEvent previous,
    @NonNull JourneyPlanEvent event
  ) {
    var previousRealtime = previous.realtimeTime();
    var scheduledTimeBetween = Duration.between(previous.plan().scheduledTime(), event.scheduledTime());
    var delay = Duration.between(previous.plan().scheduledTime(), previousRealtime);
    return switch (event.eventType()) {
      case ARRIVAL -> {
        var reducedDriveTime = scheduledTimeBetween.minus(DRIVE_TIME_REDUCTION);
        yield previousRealtime.plus(reducedDriveTime.isPositive() ? reducedDriveTime : scheduledTimeBetween);
      }
      case DEPARTURE -> switch (event.stopType()) {
        // the journey only passes the point
        case NONE -> previousRealtime.plus(PASS_THROUGH_TIME);
        // a technical stop can be skipped entirely if the journey is late
        case TECHNICAL -> reduceDelay(event, delay, scheduledTimeBetween);
        // a passenger stop takes at least one minute, the rest of the stop can be used to reduce the delay
        case PASSENGER -> {
          var skippableStopTime = scheduledTimeBetween.minus(MIN_PASSENGER_STOP_TIME);
          if (skippableStopTime.isPositive()) {
            yield reduceDelay(event, delay, skippableStopTime);
          }

          // a short stop cannot be used to reduce the delay, but a journey that arrived early does not depart early
          var departureAfterStop = previousRealtime.plus(scheduledTimeBetween);
          yield departureAfterStop.isBefore(event.scheduledTime()) ? event.scheduledTime() : departureAfterStop;
        }
      };
    };
  }

  /**
   * Reduces the given delay by the given time and applies the remaining delay to the scheduled time of the event.
   *
   * @param event     the event to predict the time of.
   * @param delay     the delay of the journey before the event.
   * @param reduction the time by which the delay can be reduced.
   * @return the scheduled time of the event plus the remaining delay, if any.
   */
  private static @NonNull LocalDateTime reduceDelay(
    @NonNull JourneyPlanEvent event,
    @NonNull Duration delay,
    @NonNull Duration reduction
  ) {
    var remainingDelay = delay.minus(reduction);
    return remainingDelay.isPositive() ? event.scheduledTime().plus(remainingDelay) : event.scheduledTime();
  }
}
