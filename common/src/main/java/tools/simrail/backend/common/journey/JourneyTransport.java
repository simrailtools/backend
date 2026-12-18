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

package tools.simrail.backend.common.journey;

import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * The identity of a train during a segment of a journey. In practice a journey always has exactly one segment, but the
 * upstream timetable delivers the identity per timetable entry, therefore it is modeled as segments.
 *
 * @param segmentIndex     the index of the segment, starting at 0.
 * @param category         the category of the train (for example {@code ROJ}).
 * @param categoryExternal the external category of the train shown to passengers, null if not available.
 * @param number           the number of the train.
 * @param type             the type of transport.
 * @param line             the line that is served by the train, null if not available.
 * @param label            the label (name) of the train, null if not available.
 * @param firstEventTime   the scheduled time of the first event of the segment, in the local time of the server.
 * @param lastEventTime    the scheduled time of the last event of the segment, in the local time of the server.
 */
public record JourneyTransport(
  int segmentIndex,
  @NonNull String category,
  @Nullable String categoryExternal,
  @NonNull String number,
  @NonNull JourneyTransportType type,
  @Nullable String line,
  @Nullable String label,
  @NonNull LocalDateTime firstEventTime,
  @NonNull LocalDateTime lastEventTime
) {

}
