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

import org.jspecify.annotations.NonNull;
import tools.simrail.backend.common.journey.JourneyEventActual;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyTransport;
import tools.simrail.backend.database.generated.jooq.tables.records.JourneyEventActualRecord;
import tools.simrail.backend.database.generated.jooq.tables.records.JourneyEventRecord;
import tools.simrail.backend.database.generated.jooq.tables.records.JourneyTransportRecord;

/**
 * Converts the generated jOOQ records of the journey tables into the shared journey models.
 */
public final class JourneyRecords {

  private JourneyRecords() {
    throw new UnsupportedOperationException();
  }

  /**
   * Converts the given journey event record into.
   *
   * @param event the journey event record to convert.
   * @return the planned event based on the given record.
   */
  public static @NonNull JourneyPlanEvent toPlanEvent(@NonNull JourneyEventRecord event) {
    return new JourneyPlanEvent(
      event.getEventIndex(),
      event.getPointId(),
      event.getEventType(),
      event.getScheduledTime(),
      event.getStopType(),
      event.getScheduledTrack(),
      event.getScheduledPlatform(),
      event.getSegmentIndex(),
      event.getMaxSpeed(),
      event.getInPlayableBorder(),
      event.getEntersPlayable(),
      event.getAdditional());
  }

  /**
   * Converts the given journey event actual record.
   *
   * @param actual the journey event actual record to convert.
   * @return the actual based on the given record.
   */
  public static @NonNull JourneyEventActual toActual(@NonNull JourneyEventActualRecord actual) {
    return new JourneyEventActual(
      actual.getEventIndex(),
      actual.getActualTime(),
      actual.getRealtimeTrack(),
      actual.getRealtimePlatform());
  }

  /**
   * Converts the given journey transport record.
   *
   * @param transport the journey transport record to convert.
   * @return the transport based on the given record.
   */
  public static @NonNull JourneyTransport toTransport(@NonNull JourneyTransportRecord transport) {
    return new JourneyTransport(
      transport.getSegmentIndex(),
      transport.getCategory(),
      transport.getCategoryExternal(),
      transport.getNumber(),
      transport.getType(),
      transport.getLine(),
      transport.getLabel(),
      transport.getFirstEventTime(),
      transport.getLastEventTime());
  }
}
