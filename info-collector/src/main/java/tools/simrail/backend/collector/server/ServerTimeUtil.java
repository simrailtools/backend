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

package tools.simrail.backend.collector.server;

import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;

/**
 * Utilities to calculate the offset of the time on a server from the real time.
 */
final class ServerTimeUtil {

  private ServerTimeUtil() {
    throw new UnsupportedOperationException();
  }

  /**
   * Calculates the seconds between the server time and UTC from the given time endpoint http response. The time when
   * the response was sent is taken from the date header of the response.
   *
   * @param serverTimeResponse the response from the SimRail api time endpoint.
   * @return the time difference between UTC and the server time in seconds, null if the server is offline.
   * @throws IllegalArgumentException if the response is not a valid server time response.
   */
  public static @Nullable Long calculateTimezoneOffsetSeconds(@NonNull ResponseEntity<String> serverTimeResponse) {
    var body = serverTimeResponse.getBody();
    var responseDateMillis = serverTimeResponse.getHeaders().getDate();
    if (body == null || responseDateMillis == -1) {
      throw new IllegalArgumentException("Server time response is missing the body or the date header");
    }

    var serverTimeMillis = parseServerTimeMillis(body);
    if (serverTimeMillis == -1) {
      // api responds with -1 if the server is offline, cannot calculate the offset in that case
      return null;
    }

    var responseTime = Instant.ofEpochMilli(responseDateMillis);
    var serverTime = Instant.ofEpochMilli(serverTimeMillis);
    return Duration.between(responseTime, serverTime).toSeconds();
  }

  /**
   * Converts the given second value to the closest hour value.
   *
   * @param seconds the seconds to convert to hours.
   * @return the closest hour value based on the given seconds.
   */
  public static int convertToHours(long seconds) {
    return (int) Math.round(seconds / 3600.0);
  }

  /**
   * Parses the server time millis from the given response body.
   *
   * @param body the body of the server time response.
   * @return the parsed server time millis.
   * @throws IllegalArgumentException if the given body is not a number.
   */
  private static long parseServerTimeMillis(@NonNull String body) {
    try {
      return Long.parseLong(body.strip());
    } catch (NumberFormatException exception) {
      throw new IllegalArgumentException("Server time response body is not a number: " + body, exception);
    }
  }
}
