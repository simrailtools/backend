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

package tools.simrail.backend.collector.configuration;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.distribution.pause.NoPauseDetector;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.micrometer.metrics.autoconfigure.MeterRegistryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.simrail.backend.collector.server.SimRailServerService;
import tools.simrail.backend.collector.util.PerServerGauge;

/**
 * Configurations for metrics. All meters of the collector are registered here and injected where they are used.
 */
@Configuration(proxyBeanMethods = false)
public final class MetricsConfiguration {

  /**
   * Disables timer pause compensation.
   */
  @Bean
  public @NonNull MeterRegistryCustomizer<MeterRegistry> noPauseDetectorCustomizer() {
    return registry -> registry.config().pauseDetector(NoPauseDetector.INSTANCE);
  }

  /**
   * Counter of the journeys that were deleted by the database retention.
   */
  @Bean("db_cleanup_deletions_total")
  public @NonNull Counter dbCleanupDeletionsTotalCounter(@NonNull MeterRegistry registry) {
    return Counter.builder("db_cleanup_deletions_total")
      .description("Total number of entries deleted from the database")
      .register(registry);
  }

  /**
   * Timer for the database retention runs.
   */
  @Bean("db_cleanup_duration_seconds")
  public @NonNull Timer dbCleanupDurationTimer(@NonNull MeterRegistry registry) {
    return Timer.builder("db_cleanup_duration_seconds")
      .description("Elapsed seconds while cleaning up old entries from the database")
      .register(registry);
  }

  /**
   * Timer for the server collection runs.
   */
  @Bean("server_collect_seconds")
  public @NonNull Timer serverCollectTimer(@NonNull MeterRegistry registry) {
    return Timer.builder("server_collect_seconds")
      .description("Elapsed time while collecting active server")
      .register(registry);
  }

  /**
   * Gauge for the number of active servers that were found during the last server collection.
   */
  @Bean("cached_active_servers")
  public @NonNull Gauge cachedActiveServersGauge(
    @NonNull MeterRegistry registry,
    @NonNull SimRailServerService serverService
  ) {
    return Gauge.builder("cached_active_servers", serverService, service -> service.getServers().size())
      .description("Number of cached active SimRail servers")
      .register(registry);
  }

  /**
   * Gauge for the count of dispatch posts that were collected.
   */
  @Bean("dispatch_post_collected")
  public @NonNull PerServerGauge dispatchPostCollectedGauge(@NonNull MeterRegistry registry) {
    return new PerServerGauge(
      registry,
      "dispatch_post_collected",
      null,
      "Number of dispatch posts that were collected");
  }

  /**
   * Timer for the dispatch posts collections.
   */
  @Bean("dispatch_post_collection_duration")
  public Meter.@NonNull MeterProvider<Timer> dispatchPostCollectionDurationTimer(@NonNull MeterRegistry registry) {
    return Timer.builder("dispatch_post_collection_seconds")
      .description("Elapsed seconds while collection dispatch posts")
      .withRegistry(registry);
  }

  /**
   * Gauge for the count of journeys that were marked as canceled.
   */
  @Bean("journey_cancelled_marked")
  public @NonNull PerServerGauge journeysMarkedAsCancelledGauge(@NonNull MeterRegistry registry) {
    return new PerServerGauge(
      registry,
      "journey_cancelled_marked",
      null,
      "Number of journeys that were marked as cancelled");
  }

  /**
   * Timer for the cancellation marking task.
   */
  @Bean("journey_cancellation_mark_duration")
  public Meter.@NonNull MeterProvider<Timer> journeyCancellationMarkingTimer(@NonNull MeterRegistry registry) {
    return Timer.builder("journey_cancellation_mark_seconds")
      .description("Elapsed seconds while marking non-spawned journeys as cancelled")
      .withRegistry(registry);
  }

  /**
   * Gauge for the number of runs that were collected in the last timetable collection.
   */
  @Bean("timetable_collected_runs")
  public @NonNull PerServerGauge timetableCollectedRunsGauge(@NonNull MeterRegistry registry) {
    return new PerServerGauge(
      registry,
      "timetable_collected_runs",
      null,
      "Number of train runs saved during timetable collection");
  }

  /**
   * Timer for the train run collection task.
   */
  @Bean("timetable_run_collect_duration")
  public Meter.@NonNull MeterProvider<Timer> timetableRunCollectTimer(@NonNull MeterRegistry registry) {
    return Timer.builder("timetable_run_collect_seconds")
      .description("Elapsed seconds while collecting train runs from timetable")
      .withRegistry(registry);
  }

  /**
   * Timer for the active train collection task.
   */
  @Bean("active_journey_collect_duration")
  public Meter.@NonNull MeterProvider<Timer> activeJourneyCollectTimer(@NonNull MeterRegistry registry) {
    return Timer.builder("active_journey_collect_seconds")
      .description("Elapsed seconds while collecting active train data on server")
      .withRegistry(registry);
  }

  /**
   * Gauge for the count of journeys that were updated during train data collection.
   */
  @Bean("active_journeys_updated")
  public @NonNull PerServerGauge updatedActiveJourneysGauge(@NonNull MeterRegistry registry) {
    return new PerServerGauge(
      registry,
      "active_journeys_updated",
      null,
      "Number of active journeys updated");
  }

  /**
   * Timer for the time taken to collect the actual vehicle compositions.
   */
  @Bean("actual_vc_collect_duration")
  public Meter.@NonNull MeterProvider<Timer> actualCompositionCollectTimer(@NonNull MeterRegistry registry) {
    return Timer.builder("actual_vehicle_composition_collect_seconds")
      .description("Elapsed seconds while collecting actual vehicle compositions")
      .withRegistry(registry);
  }
}
