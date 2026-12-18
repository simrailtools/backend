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

import org.jspecify.annotations.NonNull;
import org.springframework.boot.task.ThreadPoolTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Provides the schedulers of the collector tasks.
 */
@Configuration(proxyBeanMethods = false)
public final class TaskSchedulerConfiguration {

  /**
   * Creates a single threaded scheduler whose thread names start with the given prefix.
   *
   * @param builder          the scheduler builder of Spring Boot.
   * @param threadNamePrefix the prefix of the thread names.
   * @return a single threaded scheduler.
   */
  private static @NonNull ThreadPoolTaskScheduler singleThreadScheduler(
    @NonNull ThreadPoolTaskSchedulerBuilder builder,
    @NonNull String threadNamePrefix
  ) {
    return builder.poolSize(1).threadNamePrefix(threadNamePrefix).build();
  }

  /**
   * The default scheduler, used by all scheduled methods that do not explicitly select a scheduler.
   */
  @Bean
  @Primary
  public @NonNull ThreadPoolTaskScheduler defaultTaskScheduler(@NonNull ThreadPoolTaskSchedulerBuilder builder) {
    return builder.build();
  }

  /**
   * Single threaded scheduler for the collection of the active trains.
   */
  @Bean(name = "train_collect_scheduler")
  public @NonNull ThreadPoolTaskScheduler trainCollectionTaskScheduler(
    @NonNull ThreadPoolTaskSchedulerBuilder builder
  ) {
    return singleThreadScheduler(builder, "train-collector-thread-");
  }

  /**
   * Single threaded scheduler for the timetable ingestion.
   */
  @Bean(name = "timetable_collect_scheduler")
  public @NonNull ThreadPoolTaskScheduler timetableCollectionTaskScheduler(
    @NonNull ThreadPoolTaskSchedulerBuilder builder
  ) {
    return singleThreadScheduler(builder, "timetable-collector-thread-");
  }

  /**
   * Single threaded scheduler for marking journeys that did not spawn as canceled.
   */
  @Bean(name = "train_cancelled_marker_scheduler")
  public @NonNull ThreadPoolTaskScheduler trainCancelledMarkerTaskScheduler(
    @NonNull ThreadPoolTaskSchedulerBuilder builder
  ) {
    return singleThreadScheduler(builder, "train-cancelled-marker-thread-");
  }

  /**
   * Single threaded scheduler for the dispatch post collection.
   */
  @Bean(name = "dispatch_post_collect_scheduler")
  public @NonNull ThreadPoolTaskScheduler dispatchPostCollectionTaskScheduler(
    @NonNull ThreadPoolTaskSchedulerBuilder builder
  ) {
    return singleThreadScheduler(builder, "dispatch-post-collector-thread-");
  }

  /**
   * Single threaded scheduler for the server collection.
   */
  @Bean(name = "server_collect_scheduler")
  public @NonNull ThreadPoolTaskScheduler serverCollectionTaskScheduler(
    @NonNull ThreadPoolTaskSchedulerBuilder builder
  ) {
    return singleThreadScheduler(builder, "server-collector-thread-");
  }

  /**
   * Single threaded scheduler for the collection of the live vehicle sequences.
   */
  @Bean(name = "vehicle_collect_scheduler")
  public @NonNull ThreadPoolTaskScheduler vehicleCollectionTaskScheduler(
    @NonNull ThreadPoolTaskSchedulerBuilder builder
  ) {
    return singleThreadScheduler(builder, "vehicle-collector-thread-");
  }

  /**
   * Single threaded scheduler for the database retention.
   */
  @Bean(name = "database_cleanup_scheduler")
  public @NonNull ThreadPoolTaskScheduler databaseCleanupTaskScheduler(
    @NonNull ThreadPoolTaskSchedulerBuilder builder
  ) {
    return singleThreadScheduler(builder, "database-cleanup-thread-");
  }
}
