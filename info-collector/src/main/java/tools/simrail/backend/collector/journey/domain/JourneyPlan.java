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
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyTransport;

/**
 * The plan of a journey, built from the upstream timetable of a train run.
 *
 * @param journeyId         the id of the journey.
 * @param serverId          the id of the server on which the journey takes place.
 * @param foreignRunId      the upstream id of the train run.
 * @param firstEventTime    the scheduled time of the first event.
 * @param lastEventTime     the scheduled time of the last event.
 * @param firstPlayableTime the scheduled time of the first event in the playable area.
 * @param events            the planned events, ordered by their index. Always contains at least two events.
 * @param transports        the transport segments of the journey, ordered by their index.
 * @param vehicleResolveKey the key to predict the vehicle sequence of the journey.
 * @param timetableHash     a hash over everything in this plan that is stored in the database, stable across restarts.
 */
public record JourneyPlan(
  @NonNull UUID journeyId,
  @NonNull UUID serverId,
  @NonNull UUID foreignRunId,
  @NonNull LocalDateTime firstEventTime,
  @NonNull LocalDateTime lastEventTime,
  @Nullable LocalDateTime firstPlayableTime,
  @NonNull List<JourneyPlanEvent> events,
  @NonNull List<JourneyTransport> transports,
  @NonNull VehicleResolveKey vehicleResolveKey,
  long timetableHash
) {

}
