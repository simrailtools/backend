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

package tools.simrail.backend.collector.retention;

import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.database.generated.jooq.Tables;

/**
 * Deletes the expired rows of the tables that are not partitioned.
 */
@Repository
class RetentionRepository {

  private final DSLContext dsl;

  @Autowired
  RetentionRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Deletes all journeys, their transport segments and vehicle sequences that were first stored before the given day.
   *
   * @param dayExclusive the first day whose data is kept.
   * @return the number of journeys that were deleted.
   */
  int deleteJourneysCreatedBefore(@NonNull LocalDate dayExclusive) {
    this.dsl.deleteFrom(Tables.JOURNEY_TRANSPORT)
      .where(Tables.JOURNEY_TRANSPORT.CREATED_DAY.lessThan(dayExclusive))
      .execute();
    this.dsl.deleteFrom(Tables.JOURNEY_VEHICLE_SEQUENCE)
      .where(Tables.JOURNEY_VEHICLE_SEQUENCE.CREATED_DAY.lessThan(dayExclusive))
      .execute();
    return this.dsl.deleteFrom(Tables.JOURNEY)
      .where(Tables.JOURNEY.CREATED_DAY.lessThan(dayExclusive))
      .execute();
  }
}
