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

package tools.simrail.backend.api.journey.vehicle;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.common.vehicle.JourneyVehicle;
import tools.simrail.backend.database.generated.jooq.Tables;

/**
 * Loads the vehicle compositions of journeys.
 */
@Repository
public class VehicleSequenceRepository {

  private static final Comparator<JourneyVehicle> BY_INDEX = Comparator.comparingInt(JourneyVehicle::indexInSequence);

  private final DSLContext dsl;

  @Autowired
  VehicleSequenceRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Finds the vehicle composition of the journey with the given id.
   *
   * @param journeyId the id of the journey.
   * @return an optional holding the vehicle composition of the journey, empty if no composition is known.
   */
  public @NonNull Optional<VehicleSequenceData> findByJourneyId(@NonNull UUID journeyId) {
    return this.dsl.selectFrom(Tables.JOURNEY_VEHICLE_SEQUENCE)
      .where(Tables.JOURNEY_VEHICLE_SEQUENCE.JOURNEY_ID.eq(journeyId))
      .fetchOptional(sequence -> new VehicleSequenceData(
        sequence.getJourneyId(),
        sequence.getStatus(),
        sequence.getVehicles().stream().sorted(BY_INDEX).toList(),
        sequence.getUpdatedAt()));
  }
}
