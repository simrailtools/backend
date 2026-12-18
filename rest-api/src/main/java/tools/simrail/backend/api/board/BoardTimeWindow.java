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

package tools.simrail.backend.api.board;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.api.error.InvalidRequestException;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;

/**
 * The time window of a board, in the local time of the server. Both bounds are full minutes.
 *
 * @param from the start of the window (inclusive).
 * @param to   the end of the window (exclusive).
 */
public record BoardTimeWindow(@NonNull LocalDateTime from, @NonNull LocalDateTime to) {

  private static final Duration MAX_PAST = Duration.ofDays(14);
  private static final Duration MAX_FUTURE = Duration.ofDays(1);
  private static final Duration MAX_LENGTH = Duration.ofHours(6);
  private static final Duration DEFAULT_LENGTH = Duration.ofMinutes(30);

  /**
   * Resolves the time window of a board request. The window starts at the current server time if no start is given and
   * is 30 minutes long if no end is given.
   *
   * @param from       the requested start of the window, null to start at the current server time.
   * @param to         the requested end of the window, null for 30 minutes after the start.
   * @param serverTime the current time of the server.
   * @return the time window of the board.
   * @throws InvalidRequestException if the window is empty, too long, or starts too far in the past or future.
   */
  public static @NonNull BoardTimeWindow resolve(
    @Nullable LocalDateTime from,
    @Nullable LocalDateTime to,
    @NonNull LocalDateTime serverTime
  ) {
    var start = Objects.requireNonNullElse(from, serverTime).truncatedTo(ChronoUnit.MINUTES);
    var end = to == null ? start.plus(DEFAULT_LENGTH) : to.truncatedTo(ChronoUnit.MINUTES);
    if (!end.isAfter(start) || Duration.between(start, end).compareTo(MAX_LENGTH) > 0) {
      throw new InvalidRequestException(
        ErrorCode.INVALID_TIME_WINDOW,
        "The time window must end after it starts and must be at most 6 hours long");
    }

    if (start.isBefore(serverTime.minus(MAX_PAST)) || start.isAfter(serverTime.plus(MAX_FUTURE))) {
      throw new InvalidRequestException(
        ErrorCode.INVALID_TIME_WINDOW,
        "The time window must start at most 14 days in the past and 1 day in the future");
    }

    return new BoardTimeWindow(start, end);
  }

  /**
   * Checks if the given time is within this window.
   *
   * @param time the time to check.
   * @return true if the given time is within this window, false otherwise.
   */
  public boolean contains(@NonNull LocalDateTime time) {
    return !time.isBefore(this.from) && time.isBefore(this.to);
  }
}
