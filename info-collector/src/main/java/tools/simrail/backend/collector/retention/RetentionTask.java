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

package tools.simrail.backend.collector.retention;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PostConstruct;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.simrail.backend.database.partition.PartitionManager;

/**
 * Applies the data retention: journeys are kept for 14 days after their first ingestion. The events of the journeys are
 * partitioned by that day, so they are removed by dropping whole partitions. The partitions for the next days are
 * created ahead of time, as there is no default partition.
 */
@Component
public final class RetentionTask {

  private static final int RETENTION_DAYS = 14;
  private static final int PARTITIONS_AHEAD_DAYS = 3;
  private static final Logger LOGGER = LoggerFactory.getLogger(RetentionTask.class);

  private final PartitionManager partitionManager;
  private final RetentionRepository retentionRepository;
  private final Timer retentionDurationTimer;
  private final Counter deletedJourneysCounter;

  @Autowired
  RetentionTask(
    @NonNull PartitionManager partitionManager,
    @NonNull RetentionRepository retentionRepository,
    @NonNull @Qualifier("db_cleanup_duration_seconds") Timer retentionDurationTimer,
    @NonNull @Qualifier("db_cleanup_deletions_total") Counter deletedJourneysCounter
  ) {
    this.partitionManager = partitionManager;
    this.retentionRepository = retentionRepository;
    this.retentionDurationTimer = retentionDurationTimer;
    this.deletedJourneysCounter = deletedJourneysCounter;
  }

  /**
   * Creates the upcoming partitions on startup, before any collection task could write into them.
   */
  @PostConstruct
  public void createUpcomingPartitions() {
    var today = LocalDate.now(ZoneOffset.UTC);
    this.partitionManager.createPartitions(today, today.plusDays(PARTITIONS_AHEAD_DAYS));
  }

  /**
   * Applies the retention, based on the current day.
   */
  @Scheduled(cron = "0 0 5 * * *", zone = "UTC", scheduler = "database_cleanup_scheduler")
  public void applyRetention() {
    this.applyRetention(LocalDate.now(ZoneOffset.UTC));
  }

  /**
   * Applies the retention as if the given day were today. Must not run inside a transaction, as the partitions are
   * detached concurrently.
   *
   * @param today the day to apply the retention for.
   */
  public void applyRetention(@NonNull LocalDate today) {
    this.retentionDurationTimer.record(() -> {
      this.partitionManager.createPartitions(today, today.plusDays(PARTITIONS_AHEAD_DAYS));

      var firstKeptDay = today.minusDays(RETENTION_DAYS);
      this.partitionManager.dropPartitionsBefore(firstKeptDay);

      var deletedJourneys = this.retentionRepository.deleteJourneysCreatedBefore(firstKeptDay);
      this.deletedJourneysCounter.increment(deletedJourneys);
      LOGGER.info("Retention deleted {} journeys created before {}", deletedJourneys, firstKeptDay);
    });
  }
}
