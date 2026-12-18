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

import java.util.UUID;
import org.jspecify.annotations.NonNull;
import tools.simrail.backend.common.util.UuidV5Factory;

/**
 * Generates the ids of journeys and their events.
 */
public final class JourneyIds {

  private static final UuidV5Factory JOURNEY_ID_FACTORY =
    new UuidV5Factory(UUID.fromString("36b63943-4f28-4f1e-a333-376b39f6022e"));
  private static final UuidV5Factory EVENT_ID_FACTORY =
    new UuidV5Factory(UUID.fromString("8e5d2f4c-61a7-4b0e-9c3d-2a7f1b6e9d40"));

  private JourneyIds() {
    throw new UnsupportedOperationException();
  }

  /**
   * Get the id of the journey of the given train run on the given server.
   *
   * @param serverId the id of the server on which the train run takes place.
   * @param runId    the upstream id of the train run.
   * @return the id of the journey of the given train run.
   */
  public static @NonNull UUID journeyId(@NonNull UUID serverId, @NonNull UUID runId) {
    return JOURNEY_ID_FACTORY.create(serverId.toString() + runId);
  }

  /**
   * Get the id of the given event of the journey with the given id.
   *
   * @param journeyId the id of the journey that the event belongs to.
   * @param event     the event to get the id of.
   * @return the id of the given event.
   */
  public static @NonNull UUID eventId(@NonNull UUID journeyId, @NonNull JourneyPlanEvent event) {
    return EVENT_ID_FACTORY.create(journeyId + ":" + event.pointId() + ":" + event.eventIndex());
  }
}
