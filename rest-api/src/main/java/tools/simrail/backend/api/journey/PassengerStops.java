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

package tools.simrail.backend.api.journey;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.api.generated.openapi.model.PassengerStop;
import tools.simrail.backend.api.journey.domain.JourneyTimelineEvent;
import tools.simrail.backend.common.journey.JourneyPlanEvent;

/**
 * Builds the passenger stop (track and platform) information of journey events for the api.
 */
public final class PassengerStops {

  private PassengerStops() {
    throw new UnsupportedOperationException();
  }

  /**
   * Get the scheduled passenger stop of the given event.
   *
   * @param event the event to get the scheduled passenger stop of.
   * @return the scheduled passenger stop of the given event, null if the event has no scheduled passenger stop.
   */
  public static @Nullable PassengerStop scheduled(@NonNull JourneyPlanEvent event) {
    return of(event.scheduledTrack(), event.scheduledPlatform());
  }

  /**
   * Get if the given event is a scheduled passenger stop.
   *
   * @param event the event to check.
   * @return true if the given event is a scheduled passenger stop, false otherwise.
   */
  public static boolean isScheduledPassengerStop(@NonNull JourneyPlanEvent event) {
    return scheduled(event) != null;
  }

  /**
   * Get the realtime passenger stop of the given event.
   *
   * @param event the event to get the realtime passenger stop of.
   * @return the realtime passenger stop of the given event, null if the realtime passenger stop is unknown.
   */
  public static @Nullable PassengerStop realtime(@NonNull JourneyTimelineEvent event) {
    return of(event.realtimeTrack(), event.realtimePlatform());
  }

  /**
   * Builds a passenger stop if both the given track and platform are known.
   *
   * @param track    the track of the stop, can be null.
   * @param platform the platform of the stop, can be null.
   * @return a passenger stop with the given track and platform, null if one of them is unknown.
   */
  private static @Nullable PassengerStop of(@Nullable Integer track, @Nullable Integer platform) {
    return track == null || platform == null ? null : new PassengerStop(track, platform);
  }
}
