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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.point.SimRailPoint;
import tools.simrail.backend.common.signal.PlatformSignalProvider;

/**
 * Resolves the track and platform where a journey actually stops, based on the signal in front of the journey.
 */
final class StopInfoResolver {

  private final PlatformSignalProvider signalProvider;

  StopInfoResolver(@NonNull PlatformSignalProvider signalProvider) {
    this.signalProvider = signalProvider;
  }

  /**
   * Gets the scheduled track and platform of the given event.
   *
   * @param event the event to get the scheduled stop info of.
   * @return the scheduled track and platform of the given event, null if either of them is not scheduled.
   */
  private static @Nullable PassengerStopInfo scheduledStopInfo(@NonNull JourneyPlanEvent event) {
    var track = event.scheduledTrack();
    var platform = event.scheduledPlatform();
    return track != null && platform != null ? new PassengerStopInfo(track, platform) : null;
  }

  /**
   * Resolves the track and platform where the journey is stopping for the given passenger stop event.
   *
   * @param point        the point where the journey is located.
   * @param nextSignalId the id of the signal in front of the journey, null if unknown.
   * @param event        the planned event at the point.
   * @return the track and platform where the journey is stopping, null if the event is no passenger stop or unknown.
   */
  @Nullable PassengerStopInfo resolve(
    @NonNull SimRailPoint point,
    @Nullable String nextSignalId,
    @NonNull JourneyPlanEvent event
  ) {
    if (event.stopType() != JourneyStopType.PASSENGER) {
      return null;
    }

    var scheduledStopInfo = scheduledStopInfo(event);
    if (nextSignalId != null) {
      // signals can be reachable from multiple platforms, these are not mapped. for points flagged accordingly the
      // journey is assumed to stop at the scheduled platform in that case
      return this.signalProvider.findSignalInfo(point.id(), nextSignalId)
        .map(signal -> new PassengerStopInfo(signal.track(), signal.platform()))
        .orElse(point.assumeCorrectPlatform() ? scheduledStopInfo : null);
    }

    // without signal there is no way to validate the platform, but at stop places it is very likely the scheduled one
    return point.stopPlace() ? scheduledStopInfo : null;
  }
}
