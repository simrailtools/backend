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

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.collector.support.CollectorIntegrationTest;
import tools.simrail.backend.database.generated.jooq.Tables;

class JourneyCancelMarkingTaskIntegrationTest extends CollectorIntegrationTest {

  @Autowired
  private JourneyCancelMarkingTask cancelMarkingTask;

  @Test
  void marksJourneysThatDidNotSpawnAsCancelled() {
    var server = this.createServer();
    var otherServer = this.createServer();
    var now = LocalDateTime.now(ZoneOffset.UTC);
    var overdue = this.insertJourney(server, now.minusMinutes(11), null);
    var withinGracePeriod = this.insertJourney(server, now.minusMinutes(5), null);
    var spawned = this.insertJourney(server, now.minusMinutes(30), Instant.now());
    var neverPlayable = this.insertJourney(server, null, null);
    var otherServerOverdue = this.insertJourney(otherServer, now.minusMinutes(30), null);
    this.cancelMarkingTask.markForServer(server);

    Assertions.assertThat(this.isCancelled(overdue)).isTrue();
    Assertions.assertThat(this.isCancelled(withinGracePeriod)).isFalse();
    Assertions.assertThat(this.isCancelled(spawned)).isFalse();
    Assertions.assertThat(this.isCancelled(neverPlayable)).isFalse();
    Assertions.assertThat(this.isCancelled(otherServerOverdue)).isFalse();
  }

  private UUID insertJourney(
    SimRailServerDescriptor server,
    @Nullable LocalDateTime firstPlayableTime,
    @Nullable Instant firstSeenTime
  ) {
    var journeyId = UUID.randomUUID();
    var now = LocalDateTime.now(ZoneOffset.UTC);
    this.dsl.insertInto(Tables.JOURNEY)
      .set(Tables.JOURNEY.ID, journeyId)
      .set(Tables.JOURNEY.SERVER_ID, server.id())
      .set(Tables.JOURNEY.FOREIGN_RUN_ID, UUID.randomUUID())
      .set(Tables.JOURNEY.CREATED_DAY, LocalDate.now(ZoneOffset.UTC))
      .set(Tables.JOURNEY.FIRST_EVENT_TIME, now.minusHours(1))
      .set(Tables.JOURNEY.LAST_EVENT_TIME, now.plusHours(1))
      .set(Tables.JOURNEY.FIRST_PLAYABLE_TIME, firstPlayableTime)
      .set(Tables.JOURNEY.TIMETABLE_HASH, 0L)
      .set(Tables.JOURNEY.FIRST_SEEN_TIME, firstSeenTime)
      .set(Tables.JOURNEY.CANCELLED, false)
      .set(Tables.JOURNEY.UPDATED_AT, Instant.now())
      .execute();
    return journeyId;
  }

  private boolean isCancelled(UUID journeyId) {
    return this.dsl.select(Tables.JOURNEY.CANCELLED)
      .from(Tables.JOURNEY)
      .where(Tables.JOURNEY.ID.eq(journeyId))
      .fetchSingle()
      .value1();
  }
}
