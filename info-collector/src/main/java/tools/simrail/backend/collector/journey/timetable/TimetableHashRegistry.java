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

package tools.simrail.backend.collector.journey.timetable;

import jakarta.annotation.PostConstruct;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.simrail.backend.collector.journey.domain.JourneyPlan;

/**
 * Remembers the timetable hash of each journey in the current upstream timetables, to only write the plans that
 * actually changed. Initially filled from the database, afterward replaced per server after each ingestion, so it only
 * holds the journeys that are still in the upstream timetable.
 */
@Component
final class TimetableHashRegistry {

  private final JourneyPlanRepository journeyPlanRepository;
  private final Map<UUID, Map<UUID, Long>> hashesByServer = new ConcurrentHashMap<>();

  @Autowired
  TimetableHashRegistry(@NonNull JourneyPlanRepository journeyPlanRepository) {
    this.journeyPlanRepository = journeyPlanRepository;
  }

  /**
   * Loads the timetable hashes of all stored journeys.
   */
  @PostConstruct
  void loadStoredHashes() {
    this.hashesByServer.putAll(this.journeyPlanRepository.findAllTimetableHashes());
  }

  /**
   * Checks if the given plan has the same timetable hash as the last known plan of the journey.
   *
   * @param plan the plan to check.
   * @return true if the plan is unchanged, false if it changed or is unknown.
   */
  boolean isUnchanged(@NonNull JourneyPlan plan) {
    var serverHashes = this.hashesByServer.getOrDefault(plan.serverId(), Map.of());
    return Objects.equals(serverHashes.get(plan.journeyId()), plan.timetableHash());
  }

  /**
   * Replaces the known timetable hashes of the given server.
   *
   * @param serverId the id of the server whose hashes are replaced.
   * @param hashes   the timetable hashes of the journeys in the current timetable of the server, by journey id.
   */
  void replaceServerHashes(@NonNull UUID serverId, @NonNull Map<UUID, Long> hashes) {
    this.hashesByServer.put(serverId, hashes);
  }
}
