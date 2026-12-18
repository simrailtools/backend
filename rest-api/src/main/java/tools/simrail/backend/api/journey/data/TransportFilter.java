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

import java.util.Set;
import org.jooq.Condition;
import org.jooq.impl.DSL;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.common.journey.JourneyTransportType;
import tools.simrail.backend.database.generated.jooq.Tables;

/**
 * A filter on the identity of the train that drives a journey.
 *
 * @param category the category that the train must have, null to not filter by category.
 * @param types    the transport types of which the train must have one, empty to not filter by type.
 */
public record TransportFilter(@Nullable String category, @NonNull Set<JourneyTransportType> types) {

  /**
   * Get if this filter does not filter anything.
   *
   * @return true if this filter does not filter anything, false otherwise.
   */
  public boolean isEmpty() {
    return this.category == null && this.types.isEmpty();
  }

  /**
   * Builds a condition that matches the rows of the journey transport table which pass this filter.
   *
   * @return a condition on the journey transport table that matches transports passing this filter.
   */
  public @NonNull Condition toCondition() {
    var categoryCondition = this.category == null
      ? DSL.noCondition()
      : Tables.JOURNEY_TRANSPORT.CATEGORY.eq(this.category);
    var typeCondition = this.types.isEmpty()
      ? DSL.noCondition()
      : Tables.JOURNEY_TRANSPORT.TYPE.in(this.types);
    return categoryCondition.and(typeCondition);
  }
}
