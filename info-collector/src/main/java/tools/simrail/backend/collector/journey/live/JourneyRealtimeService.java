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

import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.simrail.backend.collector.journey.JourneyStatusRepository;
import tools.simrail.backend.collector.journey.domain.ActiveJourneyTracker;
import tools.simrail.backend.collector.journey.domain.PointChange;
import tools.simrail.backend.collector.journey.domain.RealtimeUpdate;
import tools.simrail.backend.common.point.SimRailPoint;

/**
 * Records the realtime facts of active journeys in the database. The decisions are made by the
 * {@link ActiveJourneyTracker}, this service loads the journeys into the tracker and writes the decided facts.
 */
@Service
final class JourneyRealtimeService {

  private static final Logger LOGGER = LoggerFactory.getLogger(JourneyRealtimeService.class);

  private final ActiveJourneyTracker journeyTracker;
  private final JourneyRealtimeRepository realtimeRepository;
  private final JourneyStatusRepository statusRepository;
  private final TransactionTemplate transactionTemplate;

  @Autowired
  JourneyRealtimeService(
    @NonNull ActiveJourneyTracker journeyTracker,
    @NonNull JourneyRealtimeRepository realtimeRepository,
    @NonNull JourneyStatusRepository statusRepository,
    @NonNull TransactionTemplate transactionTemplate
  ) {
    this.journeyTracker = journeyTracker;
    this.realtimeRepository = realtimeRepository;
    this.statusRepository = statusRepository;
    this.transactionTemplate = transactionTemplate;
  }

  /**
   * Records that the given journey was seen on its server.
   *
   * @param journeyId the id of the journey that was seen.
   * @return true if the journey is stored and was marked, false if the journey is not stored yet.
   */
  boolean recordSeen(@NonNull UUID journeyId) {
    return this.statusRepository.markFirstSeen(journeyId);
  }

  /**
   * Records the realtime facts resulting from a point change of the given journey.
   *
   * @param journeyId the id of the journey whose point changed.
   * @param change    the point change.
   */
  void recordPointChange(@NonNull UUID journeyId, @NonNull PointChange change) {
    if (this.ensureTracked(journeyId)) {
      this.journeyTracker.handlePointChange(journeyId, change).ifPresent(this::write);
    }
  }

  /**
   * Records the realtime facts resulting from a changed signal in front of the given journey.
   *
   * @param journeyId    the id of the journey whose signal changed.
   * @param point        the point where the journey is located.
   * @param nextSignalId the id of the signal in front of the journey, null if unknown.
   */
  void recordSignalChange(@NonNull UUID journeyId, @NonNull SimRailPoint point, @Nullable String nextSignalId) {
    if (this.ensureTracked(journeyId)) {
      this.journeyTracker.handleSignalChange(journeyId, point, nextSignalId).ifPresent(this::write);
    }
  }

  /**
   * Records that the given journeys are no longer active. The cancellation of their remaining events is derived from
   * this when reading the journeys.
   *
   * @param journeyIds the ids of the journeys that were removed from their server.
   */
  void recordRemovals(@NonNull Set<UUID> journeyIds) {
    this.statusRepository.markLastSeen(journeyIds);
    journeyIds.forEach(this.journeyTracker::untrack);
  }

  /**
   * Ensures that the given journey is tracked, loading its state from the database if it is not tracked yet.
   *
   * @param journeyId the id of the journey to ensure is tracked.
   * @return true if the journey is tracked, false if the journey is not stored yet.
   */
  private boolean ensureTracked(@NonNull UUID journeyId) {
    if (this.journeyTracker.isTracked(journeyId)) {
      return true;
    }

    var snapshot = this.realtimeRepository.findSnapshot(journeyId);
    snapshot.ifPresent(this.journeyTracker::track);
    return snapshot.isPresent();
  }

  /**
   * Writes the given realtime update in a transaction. If writing fails the journey is no longer tracked, so that its
   * state is reloaded from the database on its next change.
   *
   * @param update the realtime update to write.
   */
  private void write(@NonNull RealtimeUpdate update) {
    try {
      this.transactionTemplate.executeWithoutResult(_ -> this.realtimeRepository.write(update));
    } catch (DataAccessException | TransactionException exception) {
      this.journeyTracker.untrack(update.journeyId());
      LOGGER.warn("Failed to write realtime update of journey {}", update.journeyId(), exception);
    }
  }
}
