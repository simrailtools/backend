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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.common.journey.JourneyPlanEvent;

/**
 * The realtime facts about a journey that must be written to the database due to a point or signal change.
 *
 * @param journeyId       the id of the journey.
 * @param serverId        the id of the server on which the journey takes place.
 * @param createdDay      the day on which the journey was first ingested (the partition key of its events).
 * @param addedEvents     the events that were added just in time, because the journey visited an unplanned point.
 * @param confirmedEvents the events that happened.
 * @param stopInfoUpdate  the new realtime stop information of an already confirmed event, null if unchanged.
 */
public record RealtimeUpdate(
  @NonNull UUID journeyId,
  @NonNull UUID serverId,
  @NonNull LocalDate createdDay,
  @NonNull List<JourneyPlanEvent> addedEvents,
  @NonNull List<ConfirmedEvent> confirmedEvents,
  @Nullable StopInfoUpdate stopInfoUpdate
) {

  /**
   * An event that happened.
   *
   * @param event      the planned event that happened.
   * @param actualTime the time on the server when the event happened.
   * @param stopInfo   the track and platform where the journey actually stopped, null if unknown.
   */
  public record ConfirmedEvent(
    @NonNull JourneyPlanEvent event,
    @NonNull LocalDateTime actualTime,
    @Nullable PassengerStopInfo stopInfo
  ) {

  }

  /**
   * A change of the track and platform where the journey actually stopped, for an event that is already confirmed.
   *
   * @param eventIndex the index of the confirmed event.
   * @param stopInfo   the track and platform where the journey actually stopped.
   */
  public record StopInfoUpdate(int eventIndex, @NonNull PassengerStopInfo stopInfo) {

  }
}
