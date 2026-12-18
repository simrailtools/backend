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

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.jooq.Field;
import org.jooq.Table;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.collector.support.CollectorIntegrationTest;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.journey.JourneyTransportType;
import tools.simrail.backend.common.vehicle.JourneyVehicleStatus;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.partition.PartitionManager;

class RetentionTaskIntegrationTest extends CollectorIntegrationTest {

  private static final LocalDate TODAY = LocalDate.now(ZoneOffset.UTC);
  private static final LocalDate EXPIRED_DAY = TODAY.minusDays(20);

  @Autowired
  private RetentionTask retentionTask;
  @Autowired
  private PartitionManager partitionManager;

  @Test
  void removesTheDataOfExpiredDays() {
    var server = this.createServer();
    this.partitionManager.createPartitions(EXPIRED_DAY, EXPIRED_DAY);
    var expiredJourney = this.insertJourney(server, EXPIRED_DAY);
    var currentJourney = this.insertJourney(server, TODAY);
    Assertions.assertThat(this.storedJourneyIds()).containsExactlyInAnyOrder(expiredJourney, currentJourney);

    this.retentionTask.applyRetention();

    Assertions.assertThat(this.storedJourneyIds()).containsExactly(currentJourney);
    Assertions.assertThat(this.journeyIdsOf(Tables.JOURNEY_EVENT, Tables.JOURNEY_EVENT.JOURNEY_ID))
      .containsExactly(currentJourney);
    Assertions.assertThat(this.journeyIdsOf(Tables.JOURNEY_EVENT_ACTUAL, Tables.JOURNEY_EVENT_ACTUAL.JOURNEY_ID))
      .containsExactly(currentJourney);
    Assertions.assertThat(this.journeyIdsOf(Tables.JOURNEY_TRANSPORT, Tables.JOURNEY_TRANSPORT.JOURNEY_ID))
      .containsExactly(currentJourney);
    var vehicleSequence = Tables.JOURNEY_VEHICLE_SEQUENCE;
    Assertions.assertThat(this.journeyIdsOf(vehicleSequence, vehicleSequence.JOURNEY_ID))
      .containsExactly(currentJourney);

    Assertions.assertThat(this.partitionExists("journey_event", EXPIRED_DAY)).isFalse();
    Assertions.assertThat(this.partitionExists("journey_event_actual", EXPIRED_DAY)).isFalse();
    for (var day = TODAY; !day.isAfter(TODAY.plusDays(3)); day = day.plusDays(1)) {
      Assertions.assertThat(this.partitionExists("journey_event", day)).isTrue();
      Assertions.assertThat(this.partitionExists("journey_event_actual", day)).isTrue();
    }
  }

  private List<UUID> storedJourneyIds() {
    return this.journeyIdsOf(Tables.JOURNEY, Tables.JOURNEY.ID);
  }

  private List<UUID> journeyIdsOf(Table<?> table, Field<UUID> journeyIdField) {
    return this.dsl.select(journeyIdField).from(table).fetch(journeyIdField);
  }

  private boolean partitionExists(String table, LocalDate day) {
    var partitionName = table + "_p" + day.format(DateTimeFormatter.BASIC_ISO_DATE);
    return this.dsl.fetchExists(this.dsl.selectOne()
      .from("pg_class")
      .where("relname = ?", partitionName));
  }

  private UUID insertJourney(SimRailServerDescriptor server, LocalDate createdDay) {
    var journeyId = UUID.randomUUID();
    var time = LocalDateTime.parse("2026-06-05T12:00");
    this.dsl.insertInto(Tables.JOURNEY)
      .set(Tables.JOURNEY.ID, journeyId)
      .set(Tables.JOURNEY.SERVER_ID, server.id())
      .set(Tables.JOURNEY.FOREIGN_RUN_ID, UUID.randomUUID())
      .set(Tables.JOURNEY.CREATED_DAY, createdDay)
      .set(Tables.JOURNEY.FIRST_EVENT_TIME, time)
      .set(Tables.JOURNEY.LAST_EVENT_TIME, time)
      .set(Tables.JOURNEY.TIMETABLE_HASH, 0L)
      .set(Tables.JOURNEY.CANCELLED, false)
      .set(Tables.JOURNEY.UPDATED_AT, Instant.now())
      .execute();
    this.dsl.insertInto(Tables.JOURNEY_TRANSPORT)
      .set(Tables.JOURNEY_TRANSPORT.JOURNEY_ID, journeyId)
      .set(Tables.JOURNEY_TRANSPORT.SEGMENT_INDEX, 0)
      .set(Tables.JOURNEY_TRANSPORT.CREATED_DAY, createdDay)
      .set(Tables.JOURNEY_TRANSPORT.SERVER_ID, server.id())
      .set(Tables.JOURNEY_TRANSPORT.CATEGORY, "ROJ")
      .set(Tables.JOURNEY_TRANSPORT.NUMBER, "12345")
      .set(Tables.JOURNEY_TRANSPORT.TYPE, JourneyTransportType.REGIONAL_TRAIN)
      .set(Tables.JOURNEY_TRANSPORT.FIRST_EVENT_TIME, time)
      .set(Tables.JOURNEY_TRANSPORT.LAST_EVENT_TIME, time)
      .execute();
    this.dsl.insertInto(Tables.JOURNEY_EVENT)
      .set(Tables.JOURNEY_EVENT.JOURNEY_ID, journeyId)
      .set(Tables.JOURNEY_EVENT.EVENT_INDEX, 0)
      .set(Tables.JOURNEY_EVENT.CREATED_DAY, createdDay)
      .set(Tables.JOURNEY_EVENT.SERVER_ID, server.id())
      .set(Tables.JOURNEY_EVENT.POINT_ID, UUID.randomUUID())
      .set(Tables.JOURNEY_EVENT.EVENT_TYPE, JourneyEventType.DEPARTURE)
      .set(Tables.JOURNEY_EVENT.SCHEDULED_TIME, time)
      .set(Tables.JOURNEY_EVENT.STOP_TYPE, JourneyStopType.NONE)
      .set(Tables.JOURNEY_EVENT.SEGMENT_INDEX, 0)
      .set(Tables.JOURNEY_EVENT.MAX_SPEED, 100)
      .set(Tables.JOURNEY_EVENT.IN_PLAYABLE_BORDER, true)
      .set(Tables.JOURNEY_EVENT.ENTERS_PLAYABLE, true)
      .set(Tables.JOURNEY_EVENT.ADDITIONAL, false)
      .execute();
    this.dsl.insertInto(Tables.JOURNEY_EVENT_ACTUAL)
      .set(Tables.JOURNEY_EVENT_ACTUAL.JOURNEY_ID, journeyId)
      .set(Tables.JOURNEY_EVENT_ACTUAL.EVENT_INDEX, 0)
      .set(Tables.JOURNEY_EVENT_ACTUAL.CREATED_DAY, createdDay)
      .set(Tables.JOURNEY_EVENT_ACTUAL.SERVER_ID, server.id())
      .set(Tables.JOURNEY_EVENT_ACTUAL.POINT_ID, UUID.randomUUID())
      .set(Tables.JOURNEY_EVENT_ACTUAL.EVENT_TYPE, JourneyEventType.DEPARTURE)
      .set(Tables.JOURNEY_EVENT_ACTUAL.ACTUAL_TIME, time)
      .execute();
    this.dsl.insertInto(Tables.JOURNEY_VEHICLE_SEQUENCE)
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.JOURNEY_ID, journeyId)
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.CREATED_DAY, createdDay)
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.RESOLVE_KEY, "key")
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.STATUS, JourneyVehicleStatus.UNKNOWN)
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.VEHICLES, List.of())
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.RAILCAR_IDS, new UUID[0])
      .set(Tables.JOURNEY_VEHICLE_SEQUENCE.UPDATED_AT, Instant.now())
      .execute();
    return journeyId;
  }
}
