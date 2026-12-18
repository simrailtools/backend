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

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.point.SimRailPoint;

/**
 * The in-memory state of a journey that is currently active on a server. Decides which realtime facts must be written
 * when the journey changes the point or the signal in front of it. Instances are only used by the collection task of
 * the server of the journey, therefore they are not thread-safe.
 */
final class ActiveJourney {

  private final ActiveJourneySnapshot snapshot;
  private final List<JourneyPlanEvent> events;
  private final Set<Integer> confirmedEventIndices;

  // the track and platform where the journey is stopping at its current point, written with the departure from it
  @Nullable
  private KnownStopInfo currentStopInfo;

  ActiveJourney(@NonNull ActiveJourneySnapshot snapshot) {
    this.snapshot = snapshot;
    this.events = new ArrayList<>(snapshot.events());
    this.confirmedEventIndices = new HashSet<>(snapshot.confirmedEventIndices());
  }

  /**
   * Constructs a JIT event for a train stop that wasn't scheduled along the route.
   *
   * @param eventIndex    the index of the event the train stopped at.
   * @param eventType     the type of event to create.
   * @param point         the point to associate with the event.
   * @param scheduledTime the current time to set as the scheduled time.
   * @param maxSpeed      the maximum speed at the event.
   * @param previousEvent the previous event.
   * @return a new jit event based on the given parameters.
   */
  private static @NonNull JourneyPlanEvent createJitEvent(
    int eventIndex,
    @NonNull JourneyEventType eventType,
    @NonNull SimRailPoint point,
    @NonNull LocalDateTime scheduledTime,
    int maxSpeed,
    @NonNull JourneyPlanEvent previousEvent
  ) {
    return new JourneyPlanEvent(
      eventIndex,
      point.id(),
      eventType,
      scheduledTime,
      JourneyStopType.NONE,
      null,
      null,
      previousEvent.segmentIndex(),
      maxSpeed,
      previousEvent.inPlayableBorder(),
      false,
      true);
  }

  /**
   * Rounds the given time to the nearest full minute (:30 and later is rounded up), like all other timetable times.
   *
   * @param time the time to round.
   * @return the given time, rounded to the closest minute.
   */
  private static @NonNull LocalDateTime roundToMinute(@NonNull LocalDateTime time) {
    var truncated = time.truncatedTo(ChronoUnit.MINUTES);
    return time.getSecond() >= 30 ? truncated.plusMinutes(1) : truncated;
  }

  /**
   * Determines the realtime facts that result from the given point change. First the departure from the previous point
   * is handled, then the arrival at the current point, to keep the events in order.
   *
   * @param change   the point change of the journey.
   * @param resolver the resolver for the track and platform where the journey stops.
   * @return the realtime facts to write, empty if nothing changed.
   */
  @NonNull Optional<RealtimeUpdate> handlePointChange(@NonNull PointChange change, @NonNull StopInfoResolver resolver) {
    var addedEvents = new ArrayList<JourneyPlanEvent>();
    var confirmedEvents = new ArrayList<RealtimeUpdate.ConfirmedEvent>();
    if (change.previousPointId() != null) {
      this.handleDeparture(change.previousPointId(), change.serverTime()).ifPresent(confirmedEvents::add);
    }

    if (change.currentPoint() != null) {
      this.handleArrival(change, resolver, addedEvents).ifPresent(confirmedEvents::add);
    }

    if (confirmedEvents.isEmpty()) {
      return Optional.empty();
    }

    return Optional.of(this.createUpdate(addedEvents, confirmedEvents, null));
  }

  /**
   * Determines the realtime facts that result from a changed signal in front of the journey while it is located at the
   * given point. The signal determines the platform where the journey actually stops, which can change after the
   * arrival (for example in Katowice the platform is only reached after passing two signals).
   *
   * @param point        the point where the journey is located.
   * @param nextSignalId the id of the signal in front of the journey, null if unknown.
   * @param resolver     the resolver for the track and platform where the journey stops.
   * @return the realtime facts to write, empty if nothing must be written.
   */
  @NonNull Optional<RealtimeUpdate> handleSignalChange(
    @NonNull SimRailPoint point,
    @Nullable String nextSignalId,
    @NonNull StopInfoResolver resolver
  ) {
    // additional events can exist for the same point, but these never have a passenger stop
    var arrival = this.findPassengerStopEvent(JourneyEventType.ARRIVAL, point.id());
    var departure = this.findPassengerStopEvent(JourneyEventType.DEPARTURE, point.id());
    var mainEvent = arrival != null ? arrival : departure;
    if (mainEvent == null) {
      return Optional.empty();
    }

    var stopInfo = resolver.resolve(point, nextSignalId, mainEvent);
    var knownStopInfo = stopInfo == null ? null : new KnownStopInfo(point.id(), stopInfo);
    if (knownStopInfo == null || knownStopInfo.equals(this.currentStopInfo)) {
      return Optional.empty();
    }

    this.currentStopInfo = knownStopInfo;
    if (arrival == null || !this.isConfirmed(arrival)) {
      // nothing to update yet, the stop info is written with the departure (or arrival) from the point
      return Optional.empty();
    }

    var stopInfoUpdate = new RealtimeUpdate.StopInfoUpdate(arrival.eventIndex(), stopInfo);
    return Optional.of(this.createUpdate(List.of(), List.of(), stopInfoUpdate));
  }

  /**
   * Handles the departure of the journey from the given point.
   *
   * @param pointId    the point the journey departed from.
   * @param serverTime the current server time.
   * @return an optional realtime event info for the departure.
   */
  private @NonNull Optional<RealtimeUpdate.ConfirmedEvent> handleDeparture(
    @NonNull UUID pointId,
    @NonNull LocalDateTime serverTime
  ) {
    var stopInfo = this.currentStopInfo;
    this.currentStopInfo = null;

    var departure = this.findEvent(JourneyEventType.DEPARTURE, pointId);
    if (departure == null || this.isConfirmed(departure)) {
      return Optional.empty();
    }

    var departureStopInfo = stopInfo != null && stopInfo.pointId().equals(pointId) ? stopInfo.stopInfo() : null;
    return Optional.of(this.confirm(departure, serverTime, departureStopInfo));
  }

  /**
   * Handles the arrival of the journey at the given point.
   *
   * @param change      the point change information triggering this.
   * @param resolver    the resolver for stop information.
   * @param addedEvents the additional events to register after this invocation completes.
   * @return an optional realtime event info for the arrival.
   */
  private @NonNull Optional<RealtimeUpdate.ConfirmedEvent> handleArrival(
    @NonNull PointChange change,
    @NonNull StopInfoResolver resolver,
    @NonNull List<JourneyPlanEvent> addedEvents
  ) {
    var point = change.currentPoint();
    var arrival = this.findEvent(JourneyEventType.ARRIVAL, point.id());
    if (arrival == null) {
      var jitEvents = this.createJitEvents(point, change.serverTime());
      if (jitEvents.isEmpty()) {
        // no arrival is possible at the first point of the journey, but the stop info is needed for the departure
        this.rememberStopInfoForDeparture(point, change.nextSignalId(), resolver);
        return Optional.empty();
      }

      this.addEvents(jitEvents);
      addedEvents.addAll(jitEvents);
      arrival = jitEvents.getFirst();
    }

    if (this.isConfirmed(arrival)) {
      return Optional.empty();
    }

    var stopInfo = resolver.resolve(point, change.nextSignalId(), arrival);
    this.currentStopInfo = stopInfo == null ? null : new KnownStopInfo(point.id(), stopInfo);
    return Optional.of(this.confirm(arrival, change.serverTime(), stopInfo));
  }

  /**
   * Stores a stop information to apply it once the journey departs.
   *
   * @param point        the point the stop info belongs to.
   * @param nextSignalId the id of the next signal.
   * @param resolver     the resolver for stop information.
   */
  private void rememberStopInfoForDeparture(
    @NonNull SimRailPoint point,
    @Nullable String nextSignalId,
    @NonNull StopInfoResolver resolver
  ) {
    var departure = this.findEvent(JourneyEventType.DEPARTURE, point.id());
    if (departure != null && !this.isConfirmed(departure)) {
      var stopInfo = resolver.resolve(point, nextSignalId, departure);
      this.currentStopInfo = stopInfo == null ? null : new KnownStopInfo(point.id(), stopInfo);
    }
  }

  /**
   * Creates the events for an arrival at a point that is not part of the plan. No events are created for points without
   * prefix (stopping points can be passed on the planned route without appearing in the timetable), when the journey
   * did not depart from any point yet (arrival at its first point), or when the journey returns to the point it
   * departed from last (for example due to reversing or a respawn after a server restart).
   *
   * @param point      the point the journey is currently at.
   * @param serverTime the current server time.
   * @return the additional events to register.
   */
  private @NonNull List<JourneyPlanEvent> createJitEvents(
    @NonNull SimRailPoint point,
    @NonNull LocalDateTime serverTime
  ) {
    if (point.prefix() == null) {
      // stop place, ignore passing of this point
      return List.of();
    }

    var lastDeparture = this.events.reversed().stream()
      .filter(event -> event.eventType() == JourneyEventType.DEPARTURE)
      .filter(this::isConfirmed)
      .findFirst()
      .orElse(null);
    if (lastDeparture == null || lastDeparture.pointId().equals(point.id())) {
      // not departed at any point yet or returned to the previous, ignore
      return List.of();
    }

    var arrivalIndex = lastDeparture.eventIndex() + 1;
    var departureIndex = lastDeparture.eventIndex() + 2;
    if (this.hasEvent(arrivalIndex) || this.hasEvent(departureIndex)) {
      return List.of();
    }

    var scheduledTime = roundToMinute(serverTime);
    var maxJourneySpeed = this.events.stream().mapToInt(JourneyPlanEvent::maxSpeed).max().orElse(point.maxSpeed());
    var maxSpeed = Math.min(maxJourneySpeed, point.maxSpeed());
    return List.of(
      createJitEvent(arrivalIndex, JourneyEventType.ARRIVAL, point, scheduledTime, maxSpeed, lastDeparture),
      createJitEvent(departureIndex, JourneyEventType.DEPARTURE, point, scheduledTime, maxSpeed, lastDeparture));
  }

  /**
   * Confirms the given scheduled event.
   *
   * @param event      the event to confirm.
   * @param actualTime the actual time the journey arrived at the point.
   * @param stopInfo   the stop information at the event.
   * @return the confirmed event based on the given parameters.
   */
  private RealtimeUpdate.@NonNull ConfirmedEvent confirm(
    @NonNull JourneyPlanEvent event,
    @NonNull LocalDateTime actualTime,
    @Nullable PassengerStopInfo stopInfo
  ) {
    this.confirmedEventIndices.add(event.eventIndex());
    return new RealtimeUpdate.ConfirmedEvent(event, actualTime, stopInfo);
  }

  /**
   * Creates a realtime update for this journey from the given changes.
   *
   * @param addedEvents     the events that were added to the journey.
   * @param confirmedEvents the events that were confirmed.
   * @param stopInfoUpdate  the updated stop information of an already confirmed event, null if not changed.
   * @return a realtime update containing the given changes.
   */
  private @NonNull RealtimeUpdate createUpdate(
    @NonNull List<JourneyPlanEvent> addedEvents,
    @NonNull List<RealtimeUpdate.ConfirmedEvent> confirmedEvents,
    RealtimeUpdate.@Nullable StopInfoUpdate stopInfoUpdate
  ) {
    return new RealtimeUpdate(
      this.snapshot.journeyId(),
      this.snapshot.serverId(),
      this.snapshot.createdDay(),
      List.copyOf(addedEvents),
      List.copyOf(confirmedEvents),
      stopInfoUpdate);
  }

  /**
   * Adds the given events to the events of this journey, keeping the events ordered by their index.
   *
   * @param addedEvents the events to add.
   */
  private void addEvents(@NonNull List<JourneyPlanEvent> addedEvents) {
    this.events.addAll(addedEvents);
    this.events.sort(Comparator.comparingInt(JourneyPlanEvent::eventIndex));
  }

  /**
   * Checks if the given event was already confirmed.
   *
   * @param event the event to check.
   * @return true if the given event was already confirmed, false otherwise.
   */
  private boolean isConfirmed(@NonNull JourneyPlanEvent event) {
    return this.confirmedEventIndices.contains(event.eventIndex());
  }

  /**
   * Checks if this journey has an event with the given index.
   *
   * @param eventIndex the index of the event to check.
   * @return true if an event with the given index exists, false otherwise.
   */
  private boolean hasEvent(int eventIndex) {
    return this.events.stream().anyMatch(event -> event.eventIndex() == eventIndex);
  }

  /**
   * Finds the first event of the given type at the given point.
   *
   * @param eventType the type of the event to find.
   * @param pointId   the id of the point of the event.
   * @return the first event of the given type at the given point, null if no such event exists.
   */
  private @Nullable JourneyPlanEvent findEvent(@NonNull JourneyEventType eventType, @NonNull UUID pointId) {
    return this.events.stream()
      .filter(event -> event.eventType() == eventType)
      .filter(event -> event.pointId().equals(pointId))
      .findFirst()
      .orElse(null);
  }

  /**
   * Finds the first event of the given type at the given point, if the journey has a passenger stop at it.
   *
   * @param eventType the type of the event to find.
   * @param pointId   the id of the point of the event.
   * @return the first event of the given type at the given point with a passenger stop, null if no such event exists.
   */
  private @Nullable JourneyPlanEvent findPassengerStopEvent(
    @NonNull JourneyEventType eventType,
    @NonNull UUID pointId
  ) {
    var event = this.findEvent(eventType, pointId);
    return event != null && event.stopType() == JourneyStopType.PASSENGER ? event : null;
  }

  /**
   * The track and platform where the journey is stopping at a point.
   *
   * @param pointId  the id of the point.
   * @param stopInfo the track and platform where the journey is stopping.
   */
  private record KnownStopInfo(@NonNull UUID pointId, @NonNull PassengerStopInfo stopInfo) {

  }
}
