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

package tools.simrail.backend.collector.journey;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.simrail.backend.collector.server.PerServerTaskRunner;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.collector.server.SimRailServerService;
import tools.simrail.backend.collector.util.PerServerGauge;

/**
 * Marks journeys as canceled that did not spawn, although they should have entered the playable area already. The
 * cancellation of the single events is derived from the journey when reading it.
 */
@Component
public final class JourneyCancelMarkingTask {

  // journeys can spawn a bit late, they are only considered canceled after this grace period
  private static final Duration SPAWN_GRACE_PERIOD = Duration.ofMinutes(10);

  private final SimRailServerService serverService;
  private final JourneyStatusRepository journeyStatusRepository;
  private final PerServerGauge cancelledJourneysGauge;
  private final Meter.MeterProvider<Timer> markingDurationTimer;

  @Autowired
  JourneyCancelMarkingTask(
    @NonNull SimRailServerService serverService,
    @NonNull JourneyStatusRepository journeyStatusRepository,
    @NonNull @Qualifier("journey_cancelled_marked") PerServerGauge cancelledJourneysGauge,
    @Qualifier("journey_cancellation_mark_duration") Meter.@NonNull MeterProvider<Timer> markingDurationTimer
  ) {
    this.serverService = serverService;
    this.journeyStatusRepository = journeyStatusRepository;
    this.cancelledJourneysGauge = cancelledJourneysGauge;
    this.markingDurationTimer = markingDurationTimer;
  }

  /**
   * Marks the journeys that did not spawn as canceled, for all known servers.
   */
  @Scheduled(initialDelay = 2, fixedDelay = 2, timeUnit = TimeUnit.MINUTES, scheduler = "train_cancelled_marker_scheduler")
  public void markUnspawnedJourneysCancelled() throws InterruptedException {
    var servers = this.serverService.getServers();
    PerServerTaskRunner.runForEachServer("journey-cancel-marking", servers, Duration.ofMinutes(1), this::markForServer);
  }

  /**
   * Marks the journeys on the given server that did not spawn as canceled.
   *
   * @param server the server whose journeys should be checked.
   */
  public void markForServer(@NonNull SimRailServerDescriptor server) {
    this.markingDurationTimer.withTag("server_code", server.code()).record(() -> {
      var cutoffTime = server.currentTime().minus(SPAWN_GRACE_PERIOD);
      var cancelledJourneys = this.journeyStatusRepository.markUnspawnedJourneysCancelled(server.id(), cutoffTime);
      this.cancelledJourneysGauge.setValue(server, cancelledJourneys);
    });
  }
}
