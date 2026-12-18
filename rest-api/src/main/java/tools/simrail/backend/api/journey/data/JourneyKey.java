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

import java.time.LocalDateTime;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import tools.simrail.backend.api.error.InvalidRequestException;
import tools.simrail.backend.api.pagination.Cursors;

/**
 * The sort key of journeys that are ordered by the scheduled time of their first event, used for keyset pagination.
 *
 * @param firstEventTime the scheduled time of the first event of the journey.
 * @param journeyId      the id of the journey.
 */
public record JourneyKey(@NonNull LocalDateTime firstEventTime, @NonNull UUID journeyId) {

  /**
   * Decodes the given cursor into a journey key.
   *
   * @param cursor the cursor to decode.
   * @return the journey key that is held by the given cursor.
   * @throws InvalidRequestException if the given cursor is invalid.
   */
  public static @NonNull JourneyKey fromCursor(@NonNull String cursor) {
    return Cursors.decode(
      cursor,
      2,
      values -> new JourneyKey(LocalDateTime.parse(values.getFirst()), UUID.fromString(values.get(1))));
  }

  /**
   * Encodes this key into a cursor.
   *
   * @return a cursor holding this key.
   */
  public @NonNull String toCursor() {
    return Cursors.encode(this.firstEventTime.toString(), this.journeyId.toString());
  }
}
