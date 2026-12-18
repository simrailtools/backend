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

package tools.simrail.backend.collector.journey.timetable;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.collector.journey.JourneyEventRecords;
import tools.simrail.backend.collector.journey.domain.JourneyPlan;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyTransport;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.records.JourneyTransportRecord;

/**
 * Writes journey plans to the database. Rows are only written when their content actually changed, and plans of
 * journeys that were already seen on their server are never changed anymore.
 */
@Repository
class JourneyPlanRepository {

  private static final List<Field<?>> UPDATABLE_EVENT_FIELDS = List.of(
    Tables.JOURNEY_EVENT.POINT_ID,
    Tables.JOURNEY_EVENT.EVENT_TYPE,
    Tables.JOURNEY_EVENT.SCHEDULED_TIME,
    Tables.JOURNEY_EVENT.STOP_TYPE,
    Tables.JOURNEY_EVENT.SCHEDULED_TRACK,
    Tables.JOURNEY_EVENT.SCHEDULED_PLATFORM,
    Tables.JOURNEY_EVENT.SEGMENT_INDEX,
    Tables.JOURNEY_EVENT.MAX_SPEED,
    Tables.JOURNEY_EVENT.IN_PLAYABLE_BORDER,
    Tables.JOURNEY_EVENT.ENTERS_PLAYABLE,
    Tables.JOURNEY_EVENT.ADDITIONAL);
  private static final List<Field<?>> UPDATABLE_TRANSPORT_FIELDS = List.of(
    Tables.JOURNEY_TRANSPORT.CATEGORY,
    Tables.JOURNEY_TRANSPORT.CATEGORY_EXTERNAL,
    Tables.JOURNEY_TRANSPORT.NUMBER,
    Tables.JOURNEY_TRANSPORT.TYPE,
    Tables.JOURNEY_TRANSPORT.LINE,
    Tables.JOURNEY_TRANSPORT.LABEL,
    Tables.JOURNEY_TRANSPORT.FIRST_EVENT_TIME,
    Tables.JOURNEY_TRANSPORT.LAST_EVENT_TIME);

  private final DSLContext dsl;

  @Autowired
  JourneyPlanRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Builds the values for an upsert that replace the stored values of the given fields with the inserted ones.
   *
   * @param fields the fields whose stored values should be replaced.
   * @return the values for an upsert, mapping each given field to its inserted value.
   */
  private static @NonNull Map<Field<?>, Field<?>> excludedValues(@NonNull List<Field<?>> fields) {
    return fields.stream().collect(Collectors.toMap(Function.identity(), DSL::excluded));
  }

  /**
   * Builds the condition for an upsert that only updates a row if any of the given fields actually changed.
   *
   * @param fields the fields to compare between the stored and the inserted row.
   * @return the condition that is true if any of the given fields changed.
   */
  private static @NonNull Condition anyChanged(@NonNull List<Field<?>> fields) {
    var excludedFields = fields.stream().<Field<?>>map(DSL::excluded).toList();
    return DSL.row(fields).isDistinctFrom(DSL.row(excludedFields));
  }

  /**
   * Finds the timetable hashes of all stored journeys, grouped by server id and journey id.
   *
   * @return the timetable hashes of all stored journeys.
   */
  @NonNull Map<UUID, Map<UUID, Long>> findAllTimetableHashes() {
    var journey = Tables.JOURNEY;
    return this.dsl.select(journey.SERVER_ID, journey.ID, journey.TIMETABLE_HASH)
      .from(journey)
      .fetch()
      .stream()
      .collect(Collectors.groupingBy(
        record -> record.get(journey.SERVER_ID),
        Collectors.toMap(record -> record.get(journey.ID), record -> record.get(journey.TIMETABLE_HASH))));
  }

  /**
   * Inserts or updates the given plan. Nothing is written if the journey was already seen on its server, or if the
   * stored plan has the same timetable hash. The creation day of a journey is never changed, as it is the partition key
   * of the journey events.
   *
   * @param plan         the plan to write.
   * @param ingestionDay the current day, used as creation day if the journey is new.
   * @return the creation day of the journey if the plan was written, empty if nothing was written.
   */
  @NonNull Optional<LocalDate> upsertPlan(@NonNull JourneyPlan plan, @NonNull LocalDate ingestionDay) {
    var createdDay = this.upsertJourney(plan, ingestionDay);
    createdDay.ifPresent(day -> {
      this.upsertTransports(plan, day);
      this.upsertEvents(plan, day);
    });
    return createdDay;
  }

  /**
   * Inserts or updates the journey row of the given plan. The row is not updated if the journey was already seen on its
   * server, or if the stored timetable hash is the same.
   *
   * @param plan         the plan to write the journey row of.
   * @param ingestionDay the current day, used as creation day if the journey is new.
   * @return the creation day of the journey if the row was written, empty if nothing was written.
   */
  private @NonNull Optional<LocalDate> upsertJourney(@NonNull JourneyPlan plan, @NonNull LocalDate ingestionDay) {
    var journey = Tables.JOURNEY;
    return this.dsl.insertInto(journey)
      .set(journey.ID, plan.journeyId())
      .set(journey.SERVER_ID, plan.serverId())
      .set(journey.FOREIGN_RUN_ID, plan.foreignRunId())
      .set(journey.CREATED_DAY, ingestionDay)
      .set(journey.FIRST_EVENT_TIME, plan.firstEventTime())
      .set(journey.LAST_EVENT_TIME, plan.lastEventTime())
      .set(journey.FIRST_PLAYABLE_TIME, plan.firstPlayableTime())
      .set(journey.TIMETABLE_HASH, plan.timetableHash())
      .set(journey.CANCELLED, false)
      .set(journey.UPDATED_AT, Instant.now())
      .onConflict(journey.ID)
      .doUpdate()
      .set(journey.FIRST_EVENT_TIME, DSL.excluded(journey.FIRST_EVENT_TIME))
      .set(journey.LAST_EVENT_TIME, DSL.excluded(journey.LAST_EVENT_TIME))
      .set(journey.FIRST_PLAYABLE_TIME, DSL.excluded(journey.FIRST_PLAYABLE_TIME))
      .set(journey.TIMETABLE_HASH, DSL.excluded(journey.TIMETABLE_HASH))
      .set(journey.CANCELLED, false)
      .set(journey.UPDATED_AT, DSL.excluded(journey.UPDATED_AT))
      .where(journey.FIRST_SEEN_TIME.isNull())
      .and(journey.TIMETABLE_HASH.isDistinctFrom(DSL.excluded(journey.TIMETABLE_HASH)))
      .returningResult(journey.CREATED_DAY)
      .fetchOptional(journey.CREATED_DAY);
  }

  /**
   * Inserts or updates the transport segments of the given plan and deletes the stored segments that are no longer part
   * of the plan.
   *
   * @param plan       the plan to write the transport segments of.
   * @param createdDay the creation day of the journey.
   */
  private void upsertTransports(@NonNull JourneyPlan plan, @NonNull LocalDate createdDay) {
    var transport = Tables.JOURNEY_TRANSPORT;
    var records = plan.transports().stream()
      .map(segment -> this.toTransportRecord(plan, createdDay, segment))
      .toList();
    this.dsl.insertInto(transport)
      .columns(transport.fields())
      .valuesOfRecords(records)
      .onConflict(transport.JOURNEY_ID, transport.SEGMENT_INDEX)
      .doUpdate()
      .set(excludedValues(UPDATABLE_TRANSPORT_FIELDS))
      .where(anyChanged(UPDATABLE_TRANSPORT_FIELDS))
      .execute();
    this.dsl.deleteFrom(transport)
      .where(transport.JOURNEY_ID.eq(plan.journeyId()))
      .and(transport.SEGMENT_INDEX.greaterOrEqual(plan.transports().size()))
      .execute();
  }

  /**
   * Inserts or updates the events of the given plan and deletes the stored events that are no longer part of the plan.
   *
   * @param plan       the plan to write the events of.
   * @param createdDay the creation day of the journey, the partition key of the events.
   */
  private void upsertEvents(@NonNull JourneyPlan plan, @NonNull LocalDate createdDay) {
    var event = Tables.JOURNEY_EVENT;
    var records = plan.events().stream()
      .map(planEvent -> JourneyEventRecords.toRecord(plan.journeyId(), plan.serverId(), createdDay, planEvent))
      .toList();
    this.dsl.insertInto(event)
      .columns(event.fields())
      .valuesOfRecords(records)
      .onConflict(event.JOURNEY_ID, event.EVENT_INDEX, event.CREATED_DAY)
      .doUpdate()
      .set(excludedValues(UPDATABLE_EVENT_FIELDS))
      .where(anyChanged(UPDATABLE_EVENT_FIELDS))
      .execute();

    var eventIndices = plan.events().stream().map(JourneyPlanEvent::eventIndex).toList();
    this.dsl.deleteFrom(event)
      .where(event.JOURNEY_ID.eq(plan.journeyId()))
      .and(event.CREATED_DAY.eq(createdDay))
      .and(event.EVENT_INDEX.notIn(eventIndices))
      .execute();
  }

  /**
   * Converts the given transport segment into a transport record.
   *
   * @param plan       the plan the transport segment belongs to.
   * @param createdDay the creation day of the journey.
   * @param segment    the transport segment to convert.
   * @return the transport record based on the given parameters.
   */
  private @NonNull JourneyTransportRecord toTransportRecord(
    @NonNull JourneyPlan plan,
    @NonNull LocalDate createdDay,
    @NonNull JourneyTransport segment
  ) {
    return new JourneyTransportRecord(
      plan.journeyId(),
      segment.segmentIndex(),
      createdDay,
      plan.serverId(),
      segment.category(),
      segment.categoryExternal(),
      segment.number(),
      segment.type(),
      segment.line(),
      segment.label(),
      segment.firstEventTime(),
      segment.lastEventTime());
  }
}
