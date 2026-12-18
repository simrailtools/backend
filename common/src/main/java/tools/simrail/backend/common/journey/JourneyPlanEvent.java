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
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * A single planned event of a journey, as stored after the timetable ingestion. Shared between the collector (which
 * builds and writes the plan) and the api (which reads it and derives the realtime state from it).
 *
 * @param eventIndex        the index of the event, unique per journey and ascending in the order of the events.
 * @param pointId           the id of the point where the event happens.
 * @param eventType         the type of the event (arrival or departure).
 * @param scheduledTime     the scheduled time of the event, in the local time of the server.
 * @param stopType          the type of stop that is planned at the point.
 * @param scheduledTrack    the scheduled track at the point, null if no passenger stop is planned.
 * @param scheduledPlatform the scheduled platform at the point, null if no passenger stop is planned.
 * @param segmentIndex      the index of the transport segment that is used for the event.
 * @param maxSpeed          the maximum speed of the train when leaving the event point, in km/h.
 * @param inPlayableBorder  if the event point is within the playable area of the map.
 * @param entersPlayable    if the journey enters the playable area of the map at this event.
 * @param additional        if the event was not part of the timetable but added while the journey was running.
 */
public record JourneyPlanEvent(
  int eventIndex,
  @NonNull UUID pointId,
  @NonNull JourneyEventType eventType,
  @NonNull LocalDateTime scheduledTime,
  @NonNull JourneyStopType stopType,
  @Nullable Integer scheduledTrack,
  @Nullable Integer scheduledPlatform,
  int segmentIndex,
  int maxSpeed,
  boolean inPlayableBorder,
  boolean entersPlayable,
  boolean additional
) {

}
