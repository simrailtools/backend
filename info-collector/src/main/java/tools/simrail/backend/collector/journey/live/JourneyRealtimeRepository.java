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

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.collector.journey.JourneyEventRecords;
import tools.simrail.backend.collector.journey.domain.ActiveJourneySnapshot;
import tools.simrail.backend.collector.journey.domain.RealtimeUpdate;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.records.JourneyEventActualRecord;

/**
 * Reads the state of active journeys and writes their realtime facts. All queries on the partitioned tables filter by
 * the creation day of the journey, so that only a single partition is touched.
 */
@Repository
class JourneyRealtimeRepository {

  private final DSLContext dsl;

  @Autowired
  JourneyRealtimeRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Loads the state of the given journey that is needed to track it as active journey.
   *
   * @param journeyId the id of the journey to load.
   * @return the state of the given journey, empty if the journey is not stored (yet).
   */
  @NonNull Optional<ActiveJourneySnapshot> findSnapshot(@NonNull UUID journeyId) {
    var journey = Tables.JOURNEY;
    var event = Tables.JOURNEY_EVENT;
    var actual = Tables.JOURNEY_EVENT_ACTUAL;
    return this.dsl.select(journey.SERVER_ID, journey.CREATED_DAY)
      .from(journey)
      .where(journey.ID.eq(journeyId))
      .fetchOptional()
      .map(journeyRecord -> {
        var createdDay = journeyRecord.value2();
        var events = this.dsl.selectFrom(event)
          .where(event.JOURNEY_ID.eq(journeyId))
          .and(event.CREATED_DAY.eq(createdDay))
          .orderBy(event.EVENT_INDEX)
          .fetch(JourneyEventRecords::toPlanEvent);
        var confirmedEventIndices = this.dsl.select(actual.EVENT_INDEX)
          .from(actual)
          .where(actual.JOURNEY_ID.eq(journeyId))
          .and(actual.CREATED_DAY.eq(createdDay))
          .fetchSet(actual.EVENT_INDEX);
        return new ActiveJourneySnapshot(journeyId, journeyRecord.value1(), createdDay, events, confirmedEventIndices);
      });
  }

  /**
   * Writes the given realtime facts. Facts that are already stored are not overwritten.
   *
   * @param update the realtime facts to write.
   */
  void write(@NonNull RealtimeUpdate update) {
    if (!update.addedEvents().isEmpty()) {
      var event = Tables.JOURNEY_EVENT;
      var records = update.addedEvents().stream()
        .map(added -> JourneyEventRecords.toRecord(update.journeyId(), update.serverId(), update.createdDay(), added))
        .toList();
      this.dsl.insertInto(event).columns(event.fields()).valuesOfRecords(records).onConflictDoNothing().execute();
    }

    if (!update.confirmedEvents().isEmpty()) {
      var actual = Tables.JOURNEY_EVENT_ACTUAL;
      var records = update.confirmedEvents().stream()
        .map(confirmed -> this.toActualRecord(update, confirmed))
        .toList();
      this.dsl.insertInto(actual).columns(actual.fields()).valuesOfRecords(records).onConflictDoNothing().execute();
    }

    var stopInfoUpdate = update.stopInfoUpdate();
    if (stopInfoUpdate != null) {
      var actual = Tables.JOURNEY_EVENT_ACTUAL;
      var stopInfo = stopInfoUpdate.stopInfo();
      this.dsl.update(actual)
        .set(actual.REALTIME_TRACK, stopInfo.track())
        .set(actual.REALTIME_PLATFORM, stopInfo.platform())
        .where(actual.JOURNEY_ID.eq(update.journeyId()))
        .and(actual.CREATED_DAY.eq(update.createdDay()))
        .and(actual.EVENT_INDEX.eq(stopInfoUpdate.eventIndex()))
        .and(DSL.row(actual.REALTIME_TRACK, actual.REALTIME_PLATFORM)
          .isDistinctFrom(stopInfo.track(), stopInfo.platform()))
        .execute();
    }

    var journey = Tables.JOURNEY;
    this.dsl.update(journey)
      .set(journey.UPDATED_AT, Instant.now())
      .where(journey.ID.eq(update.journeyId()))
      .execute();
  }

  /**
   * Converts the given confirmed event into the record of the actual event.
   *
   * @param update    the realtime update the confirmed event belongs to.
   * @param confirmed the confirmed event to convert.
   * @return the record of the actual event based on the given parameters.
   */
  private @NonNull JourneyEventActualRecord toActualRecord(
    @NonNull RealtimeUpdate update,
    RealtimeUpdate.@NonNull ConfirmedEvent confirmed
  ) {
    var event = confirmed.event();
    var stopInfo = confirmed.stopInfo();
    return new JourneyEventActualRecord(
      update.journeyId(),
      event.eventIndex(),
      update.createdDay(),
      update.serverId(),
      event.pointId(),
      event.eventType(),
      confirmed.actualTime(),
      stopInfo == null ? null : stopInfo.track(),
      stopInfo == null ? null : stopInfo.platform());
  }
}
