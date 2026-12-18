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

package tools.simrail.backend.database.partition;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jooq.DSLContext;
import org.jooq.Name;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.simrail.backend.database.generated.jooq.Tables;

/**
 * Manages the daily partitions of the partitioned journey event tables ({@code journey_event} and
 * {@code journey_event_actual}). The tables are partitioned by {@code created_day}, each partition holds the rows of
 * one day and is named {@code <table>_pYYYYMMDD}. Old data is removed by dropping whole partitions.
 */
@Component
public final class PartitionManager {

  private static final Logger LOGGER = LoggerFactory.getLogger(PartitionManager.class);

  private static final String PARTITION_NAME_INFIX = "_p";
  private static final DateTimeFormatter PARTITION_DAY_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;
  private static final Pattern PARTITION_DAY_PATTERN = Pattern.compile(PARTITION_NAME_INFIX + "(\\d{8})$");

  private static final List<PartitionedTable> PARTITIONED_TABLES = List.of(
    new PartitionedTable(Tables.JOURNEY_EVENT, ""),
    new PartitionedTable(Tables.JOURNEY_EVENT_ACTUAL, " WITH (fillfactor = 90)"));

  private static final String SELECT_PARTITIONS = """
    SELECT child.relname AS partition_name, inherits.inhdetachpending AS detach_pending
    FROM pg_catalog.pg_inherits inherits
    JOIN pg_catalog.pg_class child ON child.oid = inherits.inhrelid
    WHERE inherits.inhparent = pg_catalog.to_regclass(?)
    """;

  private final DSLContext dsl;

  @Autowired
  PartitionManager(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Builds the name of the partition of the given table that holds the rows of the given day.
   *
   * @param table the partitioned table.
   * @param day   the day of the partition.
   * @return the name of the partition of the given table for the given day.
   */
  private static @NonNull String partitionName(@NonNull Table<?> table, @NonNull LocalDate day) {
    return table.getName() + PARTITION_NAME_INFIX + day.format(PARTITION_DAY_FORMAT);
  }

  /**
   * Parses the day of the partition with the given name.
   *
   * @param partitionName the name of the partition.
   * @return an optional holding the day of the partition, empty if the name does not follow the partition naming.
   */
  private static @NonNull Optional<LocalDate> parsePartitionDay(@NonNull String partitionName) {
    var matcher = PARTITION_DAY_PATTERN.matcher(partitionName);
    if (!matcher.find()) {
      return Optional.empty();
    }

    try {
      return Optional.of(LocalDate.parse(matcher.group(1), PARTITION_DAY_FORMAT));
    } catch (DateTimeParseException _) {
      return Optional.empty();
    }
  }

  /**
   * Creates the daily partitions of all partitioned tables for the given days, if they do not exist yet.
   *
   * @param fromInclusive the first day to create the partitions for.
   * @param toInclusive   the last day to create the partitions for.
   */
  public void createPartitions(@NonNull LocalDate fromInclusive, @NonNull LocalDate toInclusive) {
    for (var day = fromInclusive; !day.isAfter(toInclusive); day = day.plusDays(1)) {
      for (var partitionedTable : PARTITIONED_TABLES) {
        this.createPartition(partitionedTable, day);
      }
    }
  }

  /**
   * Creates the partition of the given table for the given day, if it does not exist yet.
   *
   * @param partitionedTable the table to create the partition of.
   * @param day              the day to create the partition for.
   */
  private void createPartition(@NonNull PartitionedTable partitionedTable, @NonNull LocalDate day) {
    var table = partitionedTable.table();
    this.dsl.execute(
      "CREATE TABLE IF NOT EXISTS {0} PARTITION OF {1} FOR VALUES FROM ({2}) TO ({3})"
        + partitionedTable.storageParameters(),
      DSL.name(partitionName(table, day)),
      DSL.name(table.getName()),
      DSL.inline(day.toString()),
      DSL.inline(day.plusDays(1).toString()));
  }

  /**
   * Detaches and drops all daily partitions of all partitioned tables that hold days before the given day. The
   * partitions are detached concurrently, which is not possible inside a transaction, therefore this method must not be
   * called while a transaction is active.
   *
   * @param dayExclusive the first day whose partitions are kept.
   * @throws IllegalStateException if a transaction is active.
   */
  public void dropPartitionsBefore(@NonNull LocalDate dayExclusive) {
    if (TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException("Partitions cannot be detached concurrently inside a transaction");
    }

    for (var partitionedTable : PARTITIONED_TABLES) {
      var parentName = DSL.name(partitionedTable.table().getName());
      var partitions = this.dsl.fetch(SELECT_PARTITIONS, partitionedTable.table().getName());
      for (var partition : partitions) {
        var partitionName = partition.get("partition_name", String.class);
        var detachPending = partition.get("detach_pending", Boolean.class);
        var expired = parsePartitionDay(partitionName).filter(day -> day.isBefore(dayExclusive)).isPresent();
        if (expired) {
          this.dropPartition(parentName, DSL.name(partitionName), detachPending);
          LOGGER.info("Dropped expired partition {}", partitionName);
        }
      }
    }
  }

  /**
   * Detaches the given partition from its parent table and drops it afterward.
   *
   * @param parentName    the name of the partitioned parent table.
   * @param partitionName the name of the partition to drop.
   * @param detachPending if a previous concurrent detach of the partition was interrupted and must be finalized.
   */
  private void dropPartition(@NonNull Name parentName, @NonNull Name partitionName, boolean detachPending) {
    var detachMode = detachPending ? "FINALIZE" : "CONCURRENTLY";
    this.dsl.execute("ALTER TABLE {0} DETACH PARTITION {1} " + detachMode, parentName, partitionName);
    this.dsl.execute("DROP TABLE IF EXISTS {0}", partitionName);
  }

  /**
   * A table that is partitioned by day.
   *
   * @param table             the partitioned table.
   * @param storageParameters the storage parameter clause (including the leading space) for the partitions, an empty
   *                          string if none.
   */
  private record PartitionedTable(@NonNull Table<?> table, @NonNull String storageParameters) {

  }
}
