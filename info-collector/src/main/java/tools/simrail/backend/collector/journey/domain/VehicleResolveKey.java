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

package tools.simrail.backend.collector.journey.domain;

import java.time.LocalDateTime;
import java.util.UUID;
import org.jspecify.annotations.NonNull;

/**
 * The key that is used to predict the vehicle sequence of a journey from the sequence that was used by the same train
 * on the previous day. The key is built from the server, the train number and the time of the first timetable entry.
 *
 * @param serverId           the id of the server on which the journey takes place.
 * @param trainNumber        the number of the train at the first timetable entry.
 * @param firstTimetableTime the time of the first timetable entry (arrival time, or departure time if not present).
 */
public record VehicleResolveKey(
  @NonNull UUID serverId,
  @NonNull String trainNumber,
  @NonNull LocalDateTime firstTimetableTime
) {

  /**
   * Get the string value of this key, as stored in the database. The format is {@code <serverId><trainNumber><time>}
   * where the time is formatted as ISO local date time (for example {@code 2026-06-05T02:20}).
   *
   * @return the string value of this key.
   */
  public @NonNull String value() {
    return this.serverId + this.trainNumber + this.firstTimetableTime;
  }

  /**
   * Get the key of the same train on the same server, but one day earlier.
   *
   * @return the key of the same train on the previous day.
   */
  public @NonNull VehicleResolveKey previousDay() {
    return new VehicleResolveKey(this.serverId, this.trainNumber, this.firstTimetableTime.minusDays(1));
  }
}
