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

package tools.simrail.backend.api.journey.data;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.common.journey.JourneyEventActual;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyTransport;
import tools.simrail.backend.database.generated.jooq.Tables;

/**
 * Loads journeys including all their events. The events and actuals are partitioned by the creation day of the journey,
 * every query on them is therefore filtered by the journey id and the creation day of the journey.
 */
@Repository
public class JourneyRepository {

  private static final Field<List<JourneyTransport>> TRANSPORTS = DSL.multiset(
      DSL.selectFrom(Tables.JOURNEY_TRANSPORT)
        .where(Tables.JOURNEY_TRANSPORT.JOURNEY_ID.eq(Tables.JOURNEY.ID))
        .orderBy(Tables.JOURNEY_TRANSPORT.SEGMENT_INDEX))
    .convertFrom(result -> result.map(JourneyRecords::toTransport));
  private static final Field<List<JourneyPlanEvent>> EVENTS = DSL.multiset(
      DSL.selectFrom(Tables.JOURNEY_EVENT)
        .where(Tables.JOURNEY_EVENT.JOURNEY_ID.eq(Tables.JOURNEY.ID))
        .and(Tables.JOURNEY_EVENT.CREATED_DAY.eq(Tables.JOURNEY.CREATED_DAY))
        .orderBy(Tables.JOURNEY_EVENT.EVENT_INDEX))
    .convertFrom(result -> result.map(JourneyRecords::toPlanEvent));
  private static final Field<List<JourneyEventActual>> ACTUALS = DSL.multiset(
      DSL.selectFrom(Tables.JOURNEY_EVENT_ACTUAL)
        .where(Tables.JOURNEY_EVENT_ACTUAL.JOURNEY_ID.eq(Tables.JOURNEY.ID))
        .and(Tables.JOURNEY_EVENT_ACTUAL.CREATED_DAY.eq(Tables.JOURNEY.CREATED_DAY))
        .orderBy(Tables.JOURNEY_EVENT_ACTUAL.EVENT_INDEX))
    .convertFrom(result -> result.map(JourneyRecords::toActual));

  private final DSLContext dsl;

  @Autowired
  JourneyRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Converts the given record selected by {@link #selectDetails(Condition)} into journey details.
   *
   * @param record the record to convert.
   * @return the journey details based on the given record.
   */
  private static @NonNull JourneyDetails toDetails(@NonNull Record record) {
    var journey = record.into(Tables.JOURNEY);
    return new JourneyDetails(
      journey.getId(),
      journey.getServerId(),
      journey.getUpdatedAt(),
      journey.getFirstSeenTime(),
      journey.getLastSeenTime(),
      journey.getCancelled(),
      record.get(TRANSPORTS).getFirst(), // every journey has at least one transport
      record.get(EVENTS),
      record.get(ACTUALS));
  }

  /**
   * Finds the journey with the given id including all its events.
   *
   * @param id the id of the journey.
   * @return an optional holding the journey with the given id, empty if no such journey exists.
   */
  public @NonNull Optional<JourneyDetails> findDetailsById(@NonNull UUID id) {
    return this.selectDetails(Tables.JOURNEY.ID.eq(id)).stream().findFirst();
  }

  /**
   * Finds the journeys with the given ids including all their events. Unknown ids are ignored.
   *
   * @param ids the ids of the journeys.
   * @return the journeys with the given ids, in no particular order.
   */
  public @NonNull List<JourneyDetails> findDetailsByIds(@NonNull Collection<UUID> ids) {
    return ids.isEmpty() ? List.of() : this.selectDetails(Tables.JOURNEY.ID.in(ids));
  }

  /**
   * Checks if a journey with the given id exists.
   *
   * @param id the id of the journey.
   * @return true if a journey with the given id exists, false otherwise.
   */
  public boolean existsById(@NonNull UUID id) {
    return this.dsl.fetchExists(Tables.JOURNEY, Tables.JOURNEY.ID.eq(id));
  }

  /**
   * Selects the journeys matching the given condition including their transport, events and actuals.
   *
   * @param condition the condition that the journeys must match.
   * @return the journeys matching the given condition.
   */
  private @NonNull List<JourneyDetails> selectDetails(@NonNull Condition condition) {
    return this.dsl.select(Tables.JOURNEY.fields())
      .select(TRANSPORTS, EVENTS, ACTUALS)
      .from(Tables.JOURNEY)
      .where(condition)
      .fetch(JourneyRepository::toDetails);
  }
}
