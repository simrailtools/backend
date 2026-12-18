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

package tools.simrail.backend.collector.server;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.records.ServerRecord;

/**
 * Stores the collected servers in the database.
 */
@Repository
class ServerRepository {

  private final DSLContext dsl;

  @Autowired
  ServerRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Inserts the given servers or updates the stored servers. A stored server is only updated if one of its stored
   * columns actually changed, unchanged servers are not written.
   *
   * @param servers the servers to insert or update.
   */
  public void saveServers(@NonNull Collection<ServerRecord> servers) {
    var server = Tables.SERVER;
    var storedColumns = DSL.row(
      server.CODE,
      server.REGION,
      server.UTC_OFFSET_HOURS,
      server.LANGUAGE,
      server.SCENERY,
      server.TAGS,
      server.DELETED);
    var newColumns = DSL.row(
      DSL.excluded(server.CODE),
      DSL.excluded(server.REGION),
      DSL.excluded(server.UTC_OFFSET_HOURS),
      DSL.excluded(server.LANGUAGE),
      DSL.excluded(server.SCENERY),
      DSL.excluded(server.TAGS),
      DSL.excluded(server.DELETED));
    this.dsl.insertInto(server, server.fields())
      .valuesOfRecords(servers)
      .onConflict(server.ID)
      .doUpdate()
      .set(server.CODE, DSL.excluded(server.CODE))
      .set(server.REGION, DSL.excluded(server.REGION))
      .set(server.UTC_OFFSET_HOURS, DSL.excluded(server.UTC_OFFSET_HOURS))
      .set(server.LANGUAGE, DSL.excluded(server.LANGUAGE))
      .set(server.SCENERY, DSL.excluded(server.SCENERY))
      .set(server.TAGS, DSL.excluded(server.TAGS))
      .set(server.DELETED, DSL.excluded(server.DELETED))
      .set(server.UPDATED_AT, DSL.excluded(server.UPDATED_AT))
      .where(storedColumns.isDistinctFrom(newColumns))
      .execute();
  }

  /**
   * Marks all servers whose id is not contained in the given server ids set as deleted.
   *
   * @param registeredServerIds the ids of the servers that are still registered, must not be empty.
   */
  public void markUncontainedServersAsDeleted(@NonNull Set<UUID> registeredServerIds) {
    var server = Tables.SERVER;
    this.dsl.update(server)
      .set(server.DELETED, true)
      .set(server.UPDATED_AT, Instant.now())
      .where(server.DELETED.isFalse())
      .and(server.ID.notIn(registeredServerIds))
      .execute();
  }
}
