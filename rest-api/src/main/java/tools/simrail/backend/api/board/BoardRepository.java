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

package tools.simrail.backend.api.board;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.database.generated.jooq.Tables;

/**
 * Finds the journeys that are candidates for a board. Board queries are based on the game time, which is unrelated to
 * the partitioning of the events, so each query probes the board index of every partition.
 */
@Repository
public class BoardRepository {

  private final DSLContext dsl;

  @Autowired
  BoardRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Finds the journeys that are scheduled to arrive or depart at the point within the time window of the query.
   *
   * @param query the board query.
   * @return the ids of the journeys scheduled at the point within the time window.
   */
  public @NonNull Set<UUID> findJourneysScheduledAt(@NonNull BoardQuery query) {
    var event = Tables.JOURNEY_EVENT;
    return this.dsl.selectDistinct(event.JOURNEY_ID)
      .from(event)
      .where(event.POINT_ID.eq(query.pointId()))
      .and(event.SERVER_ID.eq(query.serverId()))
      .and(event.EVENT_TYPE.eq(query.eventType()))
      .and(event.SCHEDULED_TIME.ge(query.window().from()))
      .and(event.SCHEDULED_TIME.lt(query.window().to()))
      .fetchSet(event.JOURNEY_ID);
  }

  /**
   * Finds the journeys that actually arrived or departed at the point within the time window of the query.
   *
   * @param query the board query.
   * @return the ids of the journeys confirmed at the point within the time window.
   */
  public @NonNull Set<UUID> findJourneysConfirmedAt(@NonNull BoardQuery query) {
    var actual = Tables.JOURNEY_EVENT_ACTUAL;
    return this.dsl.selectDistinct(actual.JOURNEY_ID)
      .from(actual)
      .where(actual.POINT_ID.eq(query.pointId()))
      .and(actual.SERVER_ID.eq(query.serverId()))
      .and(actual.EVENT_TYPE.eq(query.eventType()))
      .and(actual.ACTUAL_TIME.ge(query.window().from()))
      .and(actual.ACTUAL_TIME.lt(query.window().to()))
      .fetchSet(actual.JOURNEY_ID);
  }

  /**
   * Finds the given journeys that arrive or depart at the point at any time.
   *
   * @param query      the board query.
   * @param journeyIds the ids of the journeys to check.
   * @return the ids of the given journeys that arrive or depart at the point.
   */
  public @NonNull Set<UUID> findJourneysPassing(@NonNull BoardQuery query, @NonNull Collection<UUID> journeyIds) {
    if (journeyIds.isEmpty()) {
      return Set.of();
    }

    var event = Tables.JOURNEY_EVENT;
    return this.dsl.selectDistinct(event.JOURNEY_ID)
      .from(event)
      .where(event.POINT_ID.eq(query.pointId()))
      .and(event.SERVER_ID.eq(query.serverId()))
      .and(event.EVENT_TYPE.eq(query.eventType()))
      .and(event.JOURNEY_ID.in(journeyIds))
      .fetchSet(event.JOURNEY_ID);
  }
}
