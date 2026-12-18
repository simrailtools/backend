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
import java.util.List;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.jooq.autoconfigure.JooqAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(classes = PartitionManagerIntegrationTest.TestApplication.class)
class PartitionManagerIntegrationTest {

  private static final LocalDate DAY = LocalDate.of(2026, 12, 18);
  private static final String SELECT_PARTITIONS = """
    SELECT child.relname
    FROM pg_catalog.pg_inherits inherits
    JOIN pg_catalog.pg_class child ON child.oid = inherits.inhrelid
    WHERE inherits.inhparent = pg_catalog.to_regclass(?)
    ORDER BY child.relname
    """;
  private static final String SELECT_STORAGE_OPTIONS = """
    SELECT array_to_string(reloptions, ',') FROM pg_catalog.pg_class WHERE relname = ?
    """;

  @Autowired
  private DSLContext dsl;
  @Autowired
  private PartitionManager partitionManager;

  @BeforeEach
  void dropAllPartitions() {
    this.partitionManager.dropPartitionsBefore(LocalDate.MAX);
  }

  private List<String> partitionsOf(String table) {
    return this.dsl.fetch(SELECT_PARTITIONS, table).getValues(0, String.class);
  }

  private String storageOptionsOf(String table) {
    return this.dsl.fetchValue(SELECT_STORAGE_OPTIONS, table).toString();
  }

  @Test
  void testCreatePartitionsCreatesOnePartitionPerDayAndTable() {
    this.partitionManager.createPartitions(DAY, DAY.plusDays(2));

    Assertions.assertThat(this.partitionsOf("journey_event"))
      .containsExactly("journey_event_p20261218", "journey_event_p20261219", "journey_event_p20261220");
    Assertions.assertThat(this.partitionsOf("journey_event_actual")).containsExactly(
      "journey_event_actual_p20261218",
      "journey_event_actual_p20261219",
      "journey_event_actual_p20261220");
  }

  @Test
  void testCreatePartitionsIsIdempotent() {
    this.partitionManager.createPartitions(DAY, DAY);
    this.partitionManager.createPartitions(DAY, DAY.plusDays(1));
    Assertions.assertThat(this.partitionsOf("journey_event"))
      .containsExactly("journey_event_p20261218", "journey_event_p20261219");
  }

  @Test
  void testActualPartitionsUseReducedFillFactor() {
    this.partitionManager.createPartitions(DAY, DAY);

    Assertions.assertThat(this.storageOptionsOf("journey_event_actual_p20261218")).isEqualTo("fillfactor=90");
  }

  @Test
  void testRowsAreRoutedIntoTheDailyPartition() {
    this.partitionManager.createPartitions(DAY, DAY);
    this.dsl.execute("""
      INSERT INTO journey_event_actual (journey_id, event_index, created_day, server_id, point_id, event_type, actual_time)
      VALUES (gen_random_uuid(), 0, DATE '2026-12-18', gen_random_uuid(), gen_random_uuid(), 'ARRIVAL', now())
      """);

    Assertions.assertThat(this.dsl.fetchCount(this.dsl.selectFrom("journey_event_actual_p20261218"))).isEqualTo(1);
  }

  @Test
  void testDropPartitionsBeforeKeepsTheGivenDay() {
    this.partitionManager.createPartitions(DAY, DAY.plusDays(2));

    this.partitionManager.dropPartitionsBefore(DAY.plusDays(1));

    Assertions.assertThat(this.partitionsOf("journey_event"))
      .containsExactly("journey_event_p20261219", "journey_event_p20261220");
    Assertions.assertThat(this.partitionsOf("journey_event_actual"))
      .containsExactly("journey_event_actual_p20261219", "journey_event_actual_p20261220");
    Assertions.assertThat(this.dsl.fetchValue("SELECT pg_catalog.to_regclass('journey_event_p20261218')")).isNull();
  }

  @SpringBootConfiguration(proxyBeanMethods = false)
  @Import(PartitionManager.class)
  @ImportAutoConfiguration({
    ServiceConnectionAutoConfiguration.class,
    DataSourceAutoConfiguration.class,
    DataSourceTransactionManagerAutoConfiguration.class,
    FlywayAutoConfiguration.class,
    JooqAutoConfiguration.class,
  })
  static class TestApplication {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
      return new PostgreSQLContainer(DockerImageName.parse("postgres:19-trixie"))
        .withTmpFs(Map.of("/var/lib/postgresql", "rw"))
        .withCommand("postgres", "-c", "fsync=off", "-c", "synchronous_commit=off", "-c", "full_page_writes=off");
    }
  }
}
