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

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.simrail.backend.common.point.SimRailPoint;
import tools.simrail.backend.common.signal.PlatformSignalProvider;

/**
 * Keeps the plan of all active journeys in memory and decides which realtime facts must be written when a journey
 * changes the point or the signal in front of it. This avoids reading the plan of a journey from the database on every
 * update. Journeys of different servers can be handled concurrently, a single journey must only be handled by the
 * collection task of its server.
 */
@Component
public final class ActiveJourneyTracker {

  private final StopInfoResolver stopInfoResolver;
  private final Map<UUID, ActiveJourney> activeJourneys = new ConcurrentHashMap<>();

  @Autowired
  ActiveJourneyTracker(@NonNull PlatformSignalProvider signalProvider) {
    this.stopInfoResolver = new StopInfoResolver(signalProvider);
  }

  /**
   * Get if the journey with the given id is currently tracked.
   *
   * @param journeyId the id of the journey to check.
   * @return true if the journey is tracked, false otherwise.
   */
  public boolean isTracked(@NonNull UUID journeyId) {
    return this.activeJourneys.containsKey(journeyId);
  }

  /**
   * Starts tracking the journey of the given snapshot, replacing the previous state of the journey (if any).
   *
   * @param snapshot the persisted state of the journey to track.
   */
  public void track(@NonNull ActiveJourneySnapshot snapshot) {
    this.activeJourneys.put(snapshot.journeyId(), new ActiveJourney(snapshot));
  }

  /**
   * Stops tracking the journey with the given id. Must be called when the journey is no longer active, or when the
   * in-memory state might differ from the database (for example after a failed write).
   *
   * @param journeyId the id of the journey to stop tracking.
   */
  public void untrack(@NonNull UUID journeyId) {
    this.activeJourneys.remove(journeyId);
  }

  /**
   * Handles a point change of the given journey. The returned facts are already applied to the in-memory state and must
   * be written to the database by the caller.
   *
   * @param journeyId the id of the journey whose point changed.
   * @param change    the point change.
   * @return the realtime facts to write, empty if the journey is not tracked or nothing must be written.
   */
  public @NonNull Optional<RealtimeUpdate> handlePointChange(@NonNull UUID journeyId, @NonNull PointChange change) {
    var journey = this.activeJourneys.get(journeyId);
    return journey == null ? Optional.empty() : journey.handlePointChange(change, this.stopInfoResolver);
  }

  /**
   * Handles a changed signal in front of the given journey while it is located at the given point. The returned facts
   * are already applied to the in-memory state and must be written to the database by the caller.
   *
   * @param journeyId    the id of the journey whose signal changed.
   * @param point        the point where the journey is located.
   * @param nextSignalId the id of the signal in front of the journey, null if unknown.
   * @return the realtime facts to write, empty if the journey is not tracked or nothing must be written.
   */
  public @NonNull Optional<RealtimeUpdate> handleSignalChange(
    @NonNull UUID journeyId,
    @NonNull SimRailPoint point,
    @Nullable String nextSignalId
  ) {
    var journey = this.activeJourneys.get(journeyId);
    return journey == null ? Optional.empty() : journey.handleSignalChange(point, nextSignalId, this.stopInfoResolver);
  }
}
