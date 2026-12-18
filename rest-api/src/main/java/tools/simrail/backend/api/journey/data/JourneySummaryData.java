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

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.api.journey.domain.JourneyStatus;
import tools.simrail.backend.api.journey.domain.JourneyTimelineCalculator;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyTransport;

/**
 * A journey with its first and last event, without loading all events of the journey.
 *
 * @param id                 the id of the journey.
 * @param serverId           the id of the server where the journey is driving.
 * @param firstSeenTime      the time when the journey was first seen driving.
 * @param lastSeenTime       the time when the journey was last seen driving.
 * @param cancelled          if the whole journey was canceled.
 * @param transport          the identity of the train that drives the journey.
 * @param origin             the first event of the journey.
 * @param originConfirmed    if the first event of the journey was confirmed.
 * @param destination        the last event of the journey.
 * @param lastConfirmedIndex the highest index of all confirmed events, null if no event was confirmed yet.
 */
public record JourneySummaryData(
  @NonNull UUID id,
  @NonNull UUID serverId,
  @Nullable Instant firstSeenTime,
  @Nullable Instant lastSeenTime,
  boolean cancelled,
  @NonNull JourneyTransport transport,
  @NonNull JourneyPlanEvent origin,
  boolean originConfirmed,
  @NonNull JourneyPlanEvent destination,
  @Nullable Integer lastConfirmedIndex
) {

  /**
   * Get if the given event of this journey is canceled.
   *
   * @param eventIndex the index of the event.
   * @param confirmed  if the event was confirmed.
   * @return true if the event is canceled, false otherwise.
   */
  public boolean isCancelled(int eventIndex, boolean confirmed) {
    var status = new JourneyStatus(this.cancelled, this.firstSeenTime, this.lastSeenTime);
    return JourneyTimelineCalculator.isCancelled(eventIndex, confirmed, this.lastConfirmedIndex, status);
  }

  /**
   * Get if the first event of this journey is canceled.
   *
   * @return true if the first event of this journey is canceled, false otherwise.
   */
  public boolean originCancelled() {
    return this.isCancelled(this.origin.eventIndex(), this.originConfirmed);
  }

  /**
   * Get if the last event of this journey is canceled. The last event is confirmed if it is the last confirmed event.
   *
   * @return true if the last event of this journey is canceled, false otherwise.
   */
  public boolean destinationCancelled() {
    var destinationIndex = this.destination.eventIndex();
    var confirmed = this.lastConfirmedIndex != null && this.lastConfirmedIndex == destinationIndex;
    return this.isCancelled(destinationIndex, confirmed);
  }
}
