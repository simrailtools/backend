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

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.simrail.backend.collector.journey.domain.JourneyPlan;
import tools.simrail.backend.collector.journey.domain.TimetableBuilder;
import tools.simrail.backend.collector.server.PerServerTaskRunner;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.collector.server.SimRailServerService;
import tools.simrail.backend.collector.util.PerServerGauge;
import tools.simrail.backend.collector.vehicle.VehicleSequenceRepository;
import tools.simrail.backend.external.sraws.SimRailAwsApiClient;

/**
 * Ingests the upstream timetables of all servers. Only the plans that changed since the last ingestion are written,
 * together with the predicted vehicle sequence of new journeys.
 */
@Component
public final class TimetableIngestionTask {

  // the number of plans that are written in a single transaction
  private static final int WRITE_BATCH_SIZE = 50;

  private final SimRailServerService serverService;
  private final SimRailAwsApiClient awsApiClient;
  private final TimetableBuilder timetableBuilder;
  private final TimetableHashRegistry hashRegistry;
  private final JourneyPlanRepository journeyPlanRepository;
  private final VehicleSequenceRepository vehicleSequenceRepository;
  private final TransactionTemplate transactionTemplate;
  private final PerServerGauge collectedRunsGauge;
  private final Meter.MeterProvider<Timer> ingestionDurationTimer;

  @Autowired
  TimetableIngestionTask(
    @NonNull SimRailServerService serverService,
    @NonNull SimRailAwsApiClient awsApiClient,
    @NonNull TimetableBuilder timetableBuilder,
    @NonNull TimetableHashRegistry hashRegistry,
    @NonNull JourneyPlanRepository journeyPlanRepository,
    @NonNull VehicleSequenceRepository vehicleSequenceRepository,
    @NonNull TransactionTemplate transactionTemplate,
    @NonNull @Qualifier("timetable_collected_runs") PerServerGauge collectedRunsGauge,
    @Qualifier("timetable_run_collect_duration") Meter.@NonNull MeterProvider<Timer> ingestionDurationTimer
  ) {
    this.serverService = serverService;
    this.awsApiClient = awsApiClient;
    this.timetableBuilder = timetableBuilder;
    this.hashRegistry = hashRegistry;
    this.journeyPlanRepository = journeyPlanRepository;
    this.vehicleSequenceRepository = vehicleSequenceRepository;
    this.transactionTemplate = transactionTemplate;
    this.collectedRunsGauge = collectedRunsGauge;
    this.ingestionDurationTimer = ingestionDurationTimer;
  }

  /**
   * Ingests the timetables of all known servers in parallel.
   */
  @Scheduled(
    initialDelay = 30,
    fixedRate = 15 * 60,
    timeUnit = TimeUnit.SECONDS,
    scheduler = "timetable_collect_scheduler")
  public void ingestTimetables() throws InterruptedException {
    var servers = this.serverService.getServers();
    PerServerTaskRunner.runForEachServer("timetable-ingestion", servers, Duration.ofMinutes(10), this::ingestForServer);
  }

  /**
   * Ingests the timetable of the given server.
   *
   * @param server the server whose timetable should be ingested.
   */
  public void ingestForServer(@NonNull SimRailServerDescriptor server) {
    this.ingestionDurationTimer.withTag("server_code", server.code()).record(() -> {
      var runs = this.awsApiClient.getTrainRuns(server.code());
      var plans = runs.stream()
        .map(run -> this.timetableBuilder.build(server.id(), run))
        .flatMap(Optional::stream)
        .toList();
      var changedPlans = plans.stream().filter(plan -> !this.hashRegistry.isUnchanged(plan)).toList();
      this.writePlans(changedPlans);

      var hashes = plans.stream().collect(Collectors.toUnmodifiableMap(
        JourneyPlan::journeyId,
        JourneyPlan::timetableHash,
        (left, _) -> left));
      this.hashRegistry.replaceServerHashes(server.id(), hashes);
      this.collectedRunsGauge.setValue(server, runs.size());
    });
  }

  /**
   * Writes the given plans in batches into the database.
   *
   * @param plans the plans to write.
   */
  private void writePlans(@NonNull List<JourneyPlan> plans) {
    var ingestionDay = LocalDate.now(ZoneOffset.UTC);
    for (var batchStart = 0; batchStart < plans.size(); batchStart += WRITE_BATCH_SIZE) {
      var batch = plans.subList(batchStart, Math.min(plans.size(), batchStart + WRITE_BATCH_SIZE));
      this.transactionTemplate.executeWithoutResult(_ -> {
        for (var plan : batch) {
          this.journeyPlanRepository.upsertPlan(plan, ingestionDay)
            .ifPresent(createdDay -> this.vehicleSequenceRepository.insertPredictedSequence(
              plan.journeyId(), createdDay, plan.vehicleResolveKey()));
        }
      });
    }
  }
}
