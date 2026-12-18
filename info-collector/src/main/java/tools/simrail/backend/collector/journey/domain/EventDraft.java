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
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyStopType;

/**
 * A planned event while the timetable is being built. The stop type and scheduled time can still change due to the
 * overlay rules, and the index is only known once all events are known.
 */
final class EventDraft {

  final UUID pointId;
  final JourneyEventType eventType;
  final TransportIdentity transport;

  final int maxSpeed;
  final boolean inPlayableBorder;
  final @Nullable Integer scheduledTrack;
  final @Nullable Integer scheduledPlatform;

  int eventIndex;
  JourneyStopType stopType;
  LocalDateTime scheduledTime;

  /**
   * Constructs a new event draft.
   *
   * @param pointId           the id of the point where the event happens.
   * @param eventType         the type of the event.
   * @param scheduledTime     the scheduled time of the event.
   * @param stopType          the type of stop at the point.
   * @param scheduledTrack    the scheduled track for passenger stops, null otherwise.
   * @param scheduledPlatform the scheduled platform for passenger stops, null otherwise.
   * @param transport         the identity of the train at the event.
   * @param maxSpeed          the max speed of the train at the event.
   * @param inPlayableBorder  if the event is within the playable area.
   */
  EventDraft(
    @NonNull UUID pointId,
    @NonNull JourneyEventType eventType,
    @NonNull LocalDateTime scheduledTime,
    @NonNull JourneyStopType stopType,
    @Nullable Integer scheduledTrack,
    @Nullable Integer scheduledPlatform,
    @NonNull TransportIdentity transport,
    int maxSpeed,
    boolean inPlayableBorder
  ) {
    this.pointId = pointId;
    this.eventType = eventType;
    this.scheduledTime = scheduledTime;
    this.stopType = stopType;
    this.scheduledTrack = scheduledTrack;
    this.scheduledPlatform = scheduledPlatform;
    this.transport = transport;
    this.maxSpeed = maxSpeed;
    this.inPlayableBorder = inPlayableBorder;
  }

  /**
   * Converts this draft into the final plan event.
   *
   * @param segmentIndex   the index of the transport segment of the event.
   * @param entersPlayable if the journey enters the playable area at this event.
   * @return the plan event of this draft.
   */
  @NonNull JourneyPlanEvent toPlanEvent(int segmentIndex, boolean entersPlayable) {
    return new JourneyPlanEvent(
      this.eventIndex,
      this.pointId,
      this.eventType,
      this.scheduledTime,
      this.stopType,
      this.scheduledTrack,
      this.scheduledPlatform,
      segmentIndex,
      this.maxSpeed,
      this.inPlayableBorder,
      entersPlayable,
      false);
  }
}
