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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import tools.simrail.backend.common.point.SimRailPointProvider;
import tools.simrail.backend.external.sraws.model.SimRailAwsTimetableEntry;

/**
 * Merges the upstream timetable entries into stops. The upstream timetable can contain multiple consecutive entries for
 * points that we model as one point (for example different parts of the same station). These are merged into one stop.
 * Entries at points that were already passed are dropped, as a journey can only visit each point once.
 */
final class TimetableStopMerger {

  private final SimRailPointProvider pointProvider;

  TimetableStopMerger(@NonNull SimRailPointProvider pointProvider) {
    this.pointProvider = pointProvider;
  }

  /**
   * Merges the given non-empty upstream timetable into stops.
   *
   * @param timetable the upstream timetable to merge, must not be empty.
   * @return the stops of the given timetable.
   */
  @NonNull List<TimetableStop> merge(@NonNull List<SimRailAwsTimetableEntry> timetable) {
    // the first entry is always kept, the merging starts at the second entry
    var currentStop = TimetableStop.copyOf(timetable.getFirst());
    var stops = new ArrayList<TimetableStop>();
    stops.add(currentStop);

    var seenPointIds = new HashSet<UUID>();
    for (var entry : timetable.subList(1, timetable.size())) {
      var point = this.pointProvider.findPointByName(entry.pointName()).orElse(null);
      if (point == null) {
        // unknown points are kept, they are filtered out later when building the events
        currentStop = TimetableStop.copyOf(entry);
        stops.add(currentStop);
      } else if (point.pointNames().contains(currentStop.pointName)) {
        // same point as the previous event, merge these
        currentStop.merge(entry);
      } else if (seenPointIds.add(point.id())) {
        // new stop, register it
        currentStop = TimetableStop.copyOf(entry);
        stops.add(currentStop);
      }
    }

    return stops;
  }
}
