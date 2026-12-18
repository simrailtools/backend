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
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jooq.AggregateFunction;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.JourneyEvent;
import tools.simrail.backend.database.generated.jooq.tables.JourneyTransport;

/**
 * Loads journey summaries: a journey with its transport and its first and last event. The terminal events and the
 * confirmation state are resolved with lookups on the primary keys instead of loading all events of a journey.
 */
@Repository
public class JourneySummaryRepository {

  private static final JourneyEvent ORIGIN = Tables.JOURNEY_EVENT.as("origin");
  private static final JourneyEvent DESTINATION = Tables.JOURNEY_EVENT.as("destination");
  private static final JourneyTransport TRANSPORT = Tables.JOURNEY_TRANSPORT.as("transport");

  private static final Condition ACTUAL_OF_JOURNEY = Tables.JOURNEY_EVENT_ACTUAL.JOURNEY_ID.eq(Tables.JOURNEY.ID)
    .and(Tables.JOURNEY_EVENT_ACTUAL.CREATED_DAY.eq(Tables.JOURNEY.CREATED_DAY));
  private static final Field<Boolean> ORIGIN_CONFIRMED = DSL.field(DSL.exists(DSL.selectOne()
    .from(Tables.JOURNEY_EVENT_ACTUAL)
    .where(ACTUAL_OF_JOURNEY)
    .and(Tables.JOURNEY_EVENT_ACTUAL.EVENT_INDEX.eq(ORIGIN.EVENT_INDEX)))).as("origin_confirmed");
  private static final Field<Integer> LAST_CONFIRMED_INDEX = DSL.field(
    DSL.select(DSL.max(Tables.JOURNEY_EVENT_ACTUAL.EVENT_INDEX))
      .from(Tables.JOURNEY_EVENT_ACTUAL)
      .where(ACTUAL_OF_JOURNEY)).as("last_confirmed_index");

  private final DSLContext dsl;

  @Autowired
  JourneySummaryRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Selects either the lowest or highest event index of the current journey, resolved on the primary key.
   *
   * @param aggregate the aggregate to apply to the event index, either min or max.
   * @return a subquery selecting the lowest or highest event index of the current journey.
   */
  private static @NonNull Field<Integer> terminalEventIndex(@NonNull AggregateFunction<Integer> aggregate) {
    return DSL.field(DSL.select(aggregate)
      .from(Tables.JOURNEY_EVENT)
      .where(Tables.JOURNEY_EVENT.JOURNEY_ID.eq(Tables.JOURNEY.ID))
      .and(Tables.JOURNEY_EVENT.CREATED_DAY.eq(Tables.JOURNEY.CREATED_DAY)));
  }

  /**
   * Finds the summaries of the journeys with the given ids. Unknown ids are ignored.
   *
   * @param ids the ids of the journeys.
   * @return the summaries of the journeys with the given ids, by journey id.
   */
  public @NonNull Map<UUID, JourneySummaryData> findSummariesByIds(@NonNull Collection<UUID> ids) {
    if (ids.isEmpty()) {
      return Map.of();
    }

    var firstSegmentIndex = DSL.select(DSL.min(Tables.JOURNEY_TRANSPORT.SEGMENT_INDEX))
      .from(Tables.JOURNEY_TRANSPORT)
      .where(Tables.JOURNEY_TRANSPORT.JOURNEY_ID.eq(Tables.JOURNEY.ID));
    var originIndex = terminalEventIndex(DSL.min(Tables.JOURNEY_EVENT.EVENT_INDEX));
    var destinationIndex = terminalEventIndex(DSL.max(Tables.JOURNEY_EVENT.EVENT_INDEX));
    return this.dsl.select(Tables.JOURNEY.fields())
      .select(TRANSPORT.fields())
      .select(ORIGIN.fields())
      .select(DESTINATION.fields())
      .select(ORIGIN_CONFIRMED, LAST_CONFIRMED_INDEX)
      .from(Tables.JOURNEY)
      .join(TRANSPORT)
      .on(TRANSPORT.JOURNEY_ID.eq(Tables.JOURNEY.ID), TRANSPORT.SEGMENT_INDEX.eq(firstSegmentIndex))
      .join(ORIGIN)
      .on(ORIGIN.JOURNEY_ID.eq(Tables.JOURNEY.ID), ORIGIN.CREATED_DAY.eq(Tables.JOURNEY.CREATED_DAY))
      .and(ORIGIN.EVENT_INDEX.eq(originIndex))
      .join(DESTINATION)
      .on(DESTINATION.JOURNEY_ID.eq(Tables.JOURNEY.ID), DESTINATION.CREATED_DAY.eq(Tables.JOURNEY.CREATED_DAY))
      .and(DESTINATION.EVENT_INDEX.eq(destinationIndex))
      .where(Tables.JOURNEY.ID.in(ids))
      .fetch(record -> {
        var journey = record.into(Tables.JOURNEY);
        return new JourneySummaryData(
          journey.getId(),
          journey.getServerId(),
          journey.getFirstSeenTime(),
          journey.getLastSeenTime(),
          journey.getCancelled(),
          JourneyRecords.toTransport(record.into(TRANSPORT)),
          JourneyRecords.toPlanEvent(record.into(ORIGIN)),
          record.get(ORIGIN_CONFIRMED),
          JourneyRecords.toPlanEvent(record.into(DESTINATION)),
          record.get(LAST_CONFIRMED_INDEX));
      })
      .stream()
      .collect(Collectors.toMap(JourneySummaryData::id, Function.identity()));
  }
}
