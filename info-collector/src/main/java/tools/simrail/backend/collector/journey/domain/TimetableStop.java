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
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.external.sraws.model.SimRailAwsTimetableEntry;

/**
 * A mutable copy of an upstream timetable entry. Consecutive entries at the same point are merged into one stop (see
 * {@link TimetableStopMerger}), which requires changing the departure time, max speed and stop information.
 */
final class TimetableStop {

  final String pointName;
  final String trainType;
  final String trainNumber;
  final LocalDateTime arrivalTime;

  int maxSpeed;
  @Nullable Integer track;
  @Nullable String platform;
  LocalDateTime departureTime;
  SimRailAwsTimetableEntry.StopType stopType;

  private TimetableStop(@NonNull SimRailAwsTimetableEntry entry) {
    this.pointName = entry.pointName();
    this.trainType = entry.trainType();
    this.trainNumber = entry.trainNumber();
    this.arrivalTime = entry.arrivalTime();
    this.departureTime = entry.departureTime();
    this.maxSpeed = entry.trainMaxAllowedSpeed();
    this.track = entry.stopTrack();
    this.platform = entry.stopPlatform();
    this.stopType = entry.stopType();
  }

  /**
   * Creates a mutable copy of the given upstream timetable entry.
   *
   * @param entry the upstream timetable entry to copy.
   * @return a mutable copy of the given timetable entry.
   */
  static @NonNull TimetableStop copyOf(@NonNull SimRailAwsTimetableEntry entry) {
    return new TimetableStop(entry);
  }

  /**
   * Merges the given entry, which is at the same point as this stop, into this stop. The departure time is taken from
   * the given entry, the highest max speed is kept and the stop information of the higher prioritized stop type wins.
   *
   * @param entry the entry at the same point to merge into this stop.
   */
  void merge(@NonNull SimRailAwsTimetableEntry entry) {
    this.departureTime = entry.departureTime();
    this.maxSpeed = Math.max(this.maxSpeed, entry.trainMaxAllowedSpeed());
    if (this.stopType.compareTo(entry.stopType()) < 0) {
      this.stopType = entry.stopType();
      this.track = entry.stopTrack();
      this.platform = entry.stopPlatform();
    }
  }
}
