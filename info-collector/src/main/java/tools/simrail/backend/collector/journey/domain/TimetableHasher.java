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

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyTransport;

/**
 * Computes the timetable hash of a journey plan.
 */
final class TimetableHasher {

  private static final VarHandle BYTE_ARRAY_LONG_VIEW_VH =
    MethodHandles.byteArrayViewVarHandle(Long.TYPE.arrayType(), ByteOrder.BIG_ENDIAN);

  private TimetableHasher() {
    throw new UnsupportedOperationException();
  }

  /**
   * Computes the hash over the given plan data.
   *
   * @param firstPlayableTime the scheduled time of the first event in the playable area, can be null.
   * @param events            the planned events of the journey.
   * @param transports        the transport segments of the journey.
   * @return the hash over the given plan data.
   */
  static long hash(
    @Nullable LocalDateTime firstPlayableTime,
    @NonNull List<JourneyPlanEvent> events,
    @NonNull List<JourneyTransport> transports
  ) {
    try {
      var md = MessageDigest.getInstance("SHA-256");
      var canonical = firstPlayableTime + "|" + events + "|" + transports;
      var digest = md.digest(canonical.getBytes(StandardCharsets.UTF_8));
      return (long) BYTE_ARRAY_LONG_VIEW_VH.get(digest, 0);
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is required to be supported by every java platform", exception);
    }
  }
}
