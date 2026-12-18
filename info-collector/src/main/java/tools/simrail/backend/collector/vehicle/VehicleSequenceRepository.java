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

package tools.simrail.backend.collector.vehicle;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.collector.journey.domain.VehicleResolveKey;
import tools.simrail.backend.common.vehicle.JourneyVehicle;
import tools.simrail.backend.common.vehicle.JourneyVehicleStatus;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.records.JourneyVehicleSequenceRecord;

/**
 * Repository for the vehicle sequences of journeys.
 */
@Repository
public class VehicleSequenceRepository {

  private final DSLContext dsl;

  @Autowired
  VehicleSequenceRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Inserts the predicted vehicle sequence of the given journey, unless the journey already has a sequence. The
   * prediction is the newest known sequence of the same train on the previous day. If no such sequence is known, the
   * sequence is inserted with status unknown and without vehicles.
   *
   * @param journeyId  the id of the journey to insert the predicted sequence for.
   * @param createdDay the day on which the journey was first ingested.
   * @param resolveKey the key to resolve the sequence of the journey.
   */
  public void insertPredictedSequence(
    @NonNull UUID journeyId,
    @NonNull LocalDate createdDay,
    @NonNull VehicleResolveKey resolveKey
  ) {
    var sequence = Tables.JOURNEY_VEHICLE_SEQUENCE;
    var previousSequence = this.dsl.select(sequence.VEHICLES, sequence.RAILCAR_IDS)
      .from(sequence)
      .where(sequence.RESOLVE_KEY.eq(resolveKey.previousDay().value()))
      .and(sequence.STATUS.ne(JourneyVehicleStatus.UNKNOWN))
      .orderBy(sequence.UPDATED_AT.desc())
      .limit(1)
      .fetchOptional();

    var record = previousSequence
      .map(previous -> new JourneyVehicleSequenceRecord(
        journeyId,
        createdDay,
        resolveKey.value(),
        JourneyVehicleStatus.PREDICTION,
        previous.value1(),
        previous.value2(),
        Instant.now()))
      .orElseGet(() -> new JourneyVehicleSequenceRecord(
        journeyId,
        createdDay,
        resolveKey.value(),
        JourneyVehicleStatus.UNKNOWN,
        List.of(),
        new UUID[0],
        Instant.now()));
    this.dsl.insertInto(sequence).set(record).onConflictDoNothing().execute();
  }

  /**
   * Finds the subset of the given journeys whose vehicle sequence is not yet confirmed by live data.
   *
   * @param journeyIds the ids of the journeys to check.
   * @return the ids of the given journeys whose vehicle sequence is not yet confirmed.
   */
  public @NonNull List<UUID> findUnconfirmedJourneyIds(@NonNull Collection<UUID> journeyIds) {
    var sequence = Tables.JOURNEY_VEHICLE_SEQUENCE;
    return this.dsl.select(sequence.JOURNEY_ID)
      .from(sequence)
      .where(sequence.JOURNEY_ID.in(journeyIds))
      .and(sequence.STATUS.ne(JourneyVehicleStatus.REAL))
      .fetch(sequence.JOURNEY_ID);
  }

  /**
   * Stores the given vehicles as the confirmed vehicle sequence of the given journey.
   *
   * @param journeyId the id of the journey whose vehicle sequence was confirmed.
   * @param vehicles  the vehicles of the journey, ordered by their index in the sequence.
   */
  public void confirmSequence(@NonNull UUID journeyId, @NonNull List<JourneyVehicle> vehicles) {
    var sequence = Tables.JOURNEY_VEHICLE_SEQUENCE;
    var railcarIds = vehicles.stream().map(JourneyVehicle::railcarId).distinct().toArray(UUID[]::new);
    this.dsl.update(sequence)
      .set(sequence.STATUS, JourneyVehicleStatus.REAL)
      .set(sequence.VEHICLES, vehicles)
      .set(sequence.RAILCAR_IDS, railcarIds)
      .set(sequence.UPDATED_AT, Instant.now())
      .where(sequence.JOURNEY_ID.eq(journeyId))
      .and(sequence.STATUS.ne(JourneyVehicleStatus.REAL))
      .execute();
  }
}
