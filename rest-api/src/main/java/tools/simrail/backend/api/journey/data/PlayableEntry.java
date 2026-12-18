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
import tools.simrail.backend.common.journey.JourneyPlanEvent;

/**
 * An event at which a journey enters the playable area of the map.
 *
 * @param journeyId the id of the journey.
 * @param event     the event at which the journey enters the playable area.
 * @param confirmed if the event was confirmed.
 */
public record PlayableEntry(@NonNull UUID journeyId, @NonNull JourneyPlanEvent event, boolean confirmed) {

  /**
   * Get the sort key of this entry.
   *
   * @return the sort key of this entry.
   */
  public @NonNull Key key() {
    return new Key(this.event.scheduledTime(), this.journeyId, this.event.eventIndex());
  }

  /**
   * The sort key of playable entries, used for keyset pagination.
   *
   * @param scheduledTime the scheduled time of the entry event.
   * @param journeyId     the id of the journey.
   * @param eventIndex    the index of the entry event.
   */
  public record Key(@NonNull LocalDateTime scheduledTime, @NonNull UUID journeyId, int eventIndex) {

    /**
     * Decodes the given cursor into a playable entry key.
     *
     * @param cursor the cursor to decode.
     * @return the playable entry key that is held by the given cursor.
     * @throws InvalidRequestException if the given cursor is invalid.
     */
    public static @NonNull Key fromCursor(@NonNull String cursor) {
      return Cursors.decode(cursor, 3, values -> new Key(
        LocalDateTime.parse(values.getFirst()),
        UUID.fromString(values.get(1)),
        Integer.parseInt(values.get(2))));
    }

    /**
     * Encodes this key into a cursor.
     *
     * @return a cursor holding this key.
     */
    public @NonNull String toCursor() {
      return Cursors.encode(
        this.scheduledTime.toString(),
        this.journeyId.toString(),
        Integer.toString(this.eventIndex));
    }
  }
}
