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
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.api.journey.domain.JourneyStatus;
import tools.simrail.backend.common.journey.JourneyEventActual;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyTransport;

/**
 * A journey with all facts that are stored about it.
 *
 * @param id            the id of the journey.
 * @param serverId      the id of the server where the journey is driving.
 * @param updatedAt     the time when the journey was last updated.
 * @param firstSeenTime the time when the journey was first seen driving, null if it did not start yet.
 * @param lastSeenTime  the time when the journey was last seen driving, null if it is still driving or did not start.
 * @param cancelled     if the whole journey was cancelled.
 * @param transport     the identity of the train that drives the journey.
 * @param events        the planned events of the journey, ordered by their index.
 * @param actuals       the confirmed events of the journey.
 */
public record JourneyDetails(
  @NonNull UUID id,
  @NonNull UUID serverId,
  @NonNull Instant updatedAt,
  @Nullable Instant firstSeenTime,
  @Nullable Instant lastSeenTime,
  boolean cancelled,
  @NonNull JourneyTransport transport,
  @NonNull List<JourneyPlanEvent> events,
  @NonNull List<JourneyEventActual> actuals
) {

  /**
   * Get the overall status of this journey.
   *
   * @return the overall status of this journey.
   */
  public @NonNull JourneyStatus status() {
    return new JourneyStatus(this.cancelled, this.firstSeenTime, this.lastSeenTime);
  }
}
