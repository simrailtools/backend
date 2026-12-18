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

package tools.simrail.backend.collector.journey;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.database.generated.jooq.Tables;

/**
 * Updates the status columns of journeys (first and last seen time, cancellation). These updates do not touch any
 * indexed column except the partial cancel candidate index, therefore they stay cheap (HOT).
 */
@Repository
public class JourneyStatusRepository {

  private final DSLContext dsl;

  @Autowired
  JourneyStatusRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Marks the journey with the given id as seen on its server. A journey that is seen again after it was removed (for
   * example after a server restart) is no longer removed or canceled.
   *
   * @param journeyId the id of the journey that was seen.
   * @return true if the journey exists, false otherwise.
   */
  public boolean markFirstSeen(@NonNull UUID journeyId) {
    var journey = Tables.JOURNEY;
    return this.dsl.update(journey)
      .set(journey.FIRST_SEEN_TIME, DSL.coalesce(journey.FIRST_SEEN_TIME, Instant.now()))
      .set(journey.LAST_SEEN_TIME, (Instant) null)
      .set(journey.CANCELLED, false)
      .set(journey.UPDATED_AT, Instant.now())
      .where(journey.ID.eq(journeyId))
      .execute() > 0;
  }

  /**
   * Marks the journeys with the given ids as no longer active on their server.
   *
   * @param journeyIds the ids of the journeys that were removed from their server.
   */
  public void markLastSeen(@NonNull Collection<UUID> journeyIds) {
    var journey = Tables.JOURNEY;
    var now = Instant.now();
    this.dsl.update(journey)
      .set(journey.LAST_SEEN_TIME, now)
      .set(journey.UPDATED_AT, now)
      .where(journey.ID.in(journeyIds))
      .execute();
  }

  /**
   * Marks all journeys on the given server as cancelled that were never seen, although they should have entered the
   * playable area before the given cutoff time.
   *
   * @param serverId   the id of the server whose journeys should be checked.
   * @param cutoffTime the server time before which the journeys should have entered the playable area.
   * @return the number of journeys that were marked as cancelled.
   */
  public int markUnspawnedJourneysCancelled(@NonNull UUID serverId, @NonNull LocalDateTime cutoffTime) {
    var journey = Tables.JOURNEY;
    return this.dsl.update(journey)
      .set(journey.CANCELLED, true)
      .set(journey.UPDATED_AT, Instant.now())
      .where(journey.SERVER_ID.eq(serverId))
      .and(journey.FIRST_SEEN_TIME.isNull())
      .and(journey.CANCELLED.isFalse())
      .and(journey.FIRST_PLAYABLE_TIME.lessThan(cutoffTime))
      .execute();
  }
}
