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

package tools.simrail.backend.collector.journey;

import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.database.generated.jooq.tables.records.JourneyEventRecord;

/**
 * Converts between planned events and their database records.
 */
public final class JourneyEventRecords {

  private JourneyEventRecords() {
    throw new UnsupportedOperationException();
  }

  /**
   * Converts the given planned event into a database record.
   *
   * @param journeyId  the id of the journey of the event.
   * @param serverId   the id of the server of the journey.
   * @param createdDay the day on which the journey was first ingested.
   * @param event      the planned event to convert.
   * @return the database record of the given event.
   */
  public static @NonNull JourneyEventRecord toRecord(
    @NonNull UUID journeyId,
    @NonNull UUID serverId,
    @NonNull LocalDate createdDay,
    @NonNull JourneyPlanEvent event
  ) {
    return new JourneyEventRecord(
      journeyId,
      event.eventIndex(),
      createdDay,
      serverId,
      event.pointId(),
      event.eventType(),
      event.scheduledTime(),
      event.stopType(),
      event.scheduledTrack(),
      event.scheduledPlatform(),
      event.segmentIndex(),
      event.maxSpeed(),
      event.inPlayableBorder(),
      event.entersPlayable(),
      event.additional());
  }

  /**
   * Converts the given database record into a planned event.
   *
   * @param record the database record to convert.
   * @return the planned event of the given record.
   */
  public static @NonNull JourneyPlanEvent toPlanEvent(@NonNull JourneyEventRecord record) {
    return new JourneyPlanEvent(
      record.getEventIndex(),
      record.getPointId(),
      record.getEventType(),
      record.getScheduledTime(),
      record.getStopType(),
      record.getScheduledTrack(),
      record.getScheduledPlatform(),
      record.getSegmentIndex(),
      record.getMaxSpeed(),
      record.getInPlayableBorder(),
      record.getEntersPlayable(),
      record.getAdditional());
  }
}
