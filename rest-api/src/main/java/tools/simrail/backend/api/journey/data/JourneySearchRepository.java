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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Records;
import org.jooq.impl.DSL;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.database.generated.jooq.Tables;

/**
 * Searches journeys and returns them page by page (keyset pagination). Only the sort keys of the matching journeys are
 * returned, the summaries of the journeys are loaded separately.
 */
@Repository
public class JourneySearchRepository {

  private final DSLContext dsl;

  @Autowired
  JourneySearchRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Builds a condition that matches journeys which have at least one event on the given date.
   *
   * @param firstEventTime the field holding the scheduled time of the first event of the journey.
   * @param lastEventTime  the field holding the scheduled time of the last event of the journey.
   * @param date           the date on which the journey must have at least one event.
   * @return a condition that matches journeys driving on the given date.
   */
  private static @NonNull Condition drivesOn(
    @NonNull Field<LocalDateTime> firstEventTime,
    @NonNull Field<LocalDateTime> lastEventTime,
    @NonNull LocalDate date
  ) {
    return firstEventTime.lt(date.plusDays(1).atStartOfDay()).and(lastEventTime.ge(date.atStartOfDay()));
  }

  /**
   * Finds the journeys of a server that are driving on the given date and are driven by a train with the given number
   * and/or line. A journey matches if at least one of its segments matches, each journey is returned only once. The
   * journeys are ordered by the scheduled time of their first event.
   *
   * @param serverId the id of the server.
   * @param date     the date on which the journeys must drive.
   * @param number   the number of the train, null to not filter by number.
   * @param line     the line served by the train, null to not filter by line.
   * @param filter   an additional filter on the train.
   * @param after    the key of the last journey of the previous page, null to get the first page.
   * @param limit    the maximum number of journeys to return.
   * @return the keys of the matching journeys, in their sort order.
   */
  public @NonNull List<JourneyKey> findByTransport(
    @NonNull UUID serverId,
    @NonNull LocalDate date,
    @Nullable String number,
    @Nullable String line,
    @NonNull TransportFilter filter,
    @Nullable JourneyKey after,
    int limit
  ) {
    var journey = Tables.JOURNEY;
    var transport = Tables.JOURNEY_TRANSPORT;
    var numberCondition = number == null ? DSL.noCondition() : transport.NUMBER.eq(number);
    var lineCondition = line == null ? DSL.noCondition() : transport.LINE.eq(line);
    var matchingSegmentCondition = DSL.exists(DSL.selectOne()
      .from(transport)
      .where(transport.JOURNEY_ID.eq(journey.ID))
      .and(transport.SERVER_ID.eq(serverId))
      .and(numberCondition)
      .and(lineCondition)
      .and(drivesOn(transport.FIRST_EVENT_TIME, transport.LAST_EVENT_TIME, date))
      .and(filter.toCondition()));
    var keysetCondition = after == null
      ? DSL.noCondition()
      : DSL.row(journey.FIRST_EVENT_TIME, journey.ID).gt(after.firstEventTime(), after.journeyId());
    return this.dsl.select(journey.FIRST_EVENT_TIME, journey.ID)
      .from(journey)
      .where(journey.SERVER_ID.eq(serverId))
      .and(matchingSegmentCondition)
      .and(keysetCondition)
      .orderBy(journey.FIRST_EVENT_TIME, journey.ID)
      .limit(limit)
      .fetch(Records.mapping(JourneyKey::new));
  }

  /**
   * Finds the journeys of a server that are driving on the given date and whose vehicle composition contains all the
   * given railcars. The journeys are ordered by the scheduled time of their first event.
   *
   * @param serverId   the id of the server.
   * @param date       the date on which the journeys must drive.
   * @param railcarIds the ids of the railcars that must all be part of the vehicle composition.
   * @param filter     an additional filter on the train.
   * @param after      the key of the last journey of the previous page, null to get the first page.
   * @param limit      the maximum number of journeys to return.
   * @return the keys of the matching journeys, in their sort order.
   */
  public @NonNull List<JourneyKey> findByRailcars(
    @NonNull UUID serverId,
    @NonNull LocalDate date,
    @NonNull Set<UUID> railcarIds,
    @NonNull TransportFilter filter,
    @Nullable JourneyKey after,
    int limit
  ) {
    var journey = Tables.JOURNEY;
    var vehicles = Tables.JOURNEY_VEHICLE_SEQUENCE;
    var requiredRailcars = DSL.val(railcarIds.toArray(UUID[]::new), vehicles.RAILCAR_IDS.getDataType());
    var transportCondition = filter.isEmpty()
      ? DSL.noCondition()
      : DSL.exists(DSL.selectOne()
        .from(Tables.JOURNEY_TRANSPORT)
        .where(Tables.JOURNEY_TRANSPORT.JOURNEY_ID.eq(journey.ID))
        .and(filter.toCondition()));
    var keysetCondition = after == null
      ? DSL.noCondition()
      : DSL.row(journey.FIRST_EVENT_TIME, journey.ID).gt(after.firstEventTime(), after.journeyId());
    return this.dsl.select(journey.FIRST_EVENT_TIME, journey.ID)
      .from(journey)
      .join(vehicles)
      .on(vehicles.JOURNEY_ID.eq(journey.ID))
      .where(journey.SERVER_ID.eq(serverId))
      .and(drivesOn(journey.FIRST_EVENT_TIME, journey.LAST_EVENT_TIME, date))
      .and(DSL.condition("{0} @> {1}", vehicles.RAILCAR_IDS, requiredRailcars))
      .and(transportCondition)
      .and(keysetCondition)
      .orderBy(journey.FIRST_EVENT_TIME, journey.ID)
      .limit(limit)
      .fetch(Records.mapping(JourneyKey::new));
  }

  /**
   * Finds the events at which journeys of a server enter the playable area within the given time window. The entries
   * are ordered by their scheduled time.
   *
   * @param serverId the id of the server.
   * @param from     the start of the time window (inclusive).
   * @param to       the end of the time window (exclusive).
   * @param filter   a filter on the train that drives the journey at the entry event.
   * @param after    the key of the last entry of the previous page, null to get the first page.
   * @param limit    the maximum number of entries to return.
   * @return the matching playable entries, in their sort order.
   */
  public @NonNull List<PlayableEntry> findPlayableEntries(
    @NonNull UUID serverId,
    @NonNull LocalDateTime from,
    @NonNull LocalDateTime to,
    @NonNull TransportFilter filter,
    PlayableEntry.@Nullable Key after,
    int limit
  ) {
    var event = Tables.JOURNEY_EVENT;
    var actual = Tables.JOURNEY_EVENT_ACTUAL;
    Field<Boolean> confirmed = DSL.field(DSL.exists(DSL.selectOne()
      .from(actual)
      .where(actual.JOURNEY_ID.eq(event.JOURNEY_ID))
      .and(actual.CREATED_DAY.eq(event.CREATED_DAY))
      .and(actual.EVENT_INDEX.eq(event.EVENT_INDEX)))).as("confirmed");
    var transportCondition = filter.isEmpty()
      ? DSL.noCondition()
      : DSL.exists(DSL.selectOne()
        .from(Tables.JOURNEY_TRANSPORT)
        .where(Tables.JOURNEY_TRANSPORT.JOURNEY_ID.eq(event.JOURNEY_ID))
        .and(Tables.JOURNEY_TRANSPORT.SEGMENT_INDEX.eq(event.SEGMENT_INDEX))
        .and(filter.toCondition()));
    var keysetCondition = after == null
      ? DSL.noCondition()
      : DSL.row(event.SCHEDULED_TIME, event.JOURNEY_ID, event.EVENT_INDEX)
        .gt(after.scheduledTime(), after.journeyId(), after.eventIndex());
    return this.dsl.select(event.fields())
      .select(confirmed)
      .from(event)
      .where(event.SERVER_ID.eq(serverId))
      .and(DSL.condition(event.ENTERS_PLAYABLE))
      .and(event.SCHEDULED_TIME.ge(from))
      .and(event.SCHEDULED_TIME.lt(to))
      .and(transportCondition)
      .and(keysetCondition)
      .orderBy(event.SCHEDULED_TIME, event.JOURNEY_ID, event.EVENT_INDEX)
      .limit(limit)
      .fetch(record -> {
        var entryEvent = record.into(event);
        var planEvent = JourneyRecords.toPlanEvent(entryEvent);
        return new PlayableEntry(entryEvent.getJourneyId(), planEvent, record.get(confirmed));
      });
  }
}
