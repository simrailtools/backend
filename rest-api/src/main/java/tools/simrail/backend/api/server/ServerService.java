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

package tools.simrail.backend.api.server;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.simrail.backend.api.generated.openapi.model.Server;
import tools.simrail.backend.database.generated.jooq.tables.records.ServerRecord;

/**
 * Provides the servers combined with their live online state.
 */
@Service
final class ServerService {

  private final ServerApiMapper serverMapper;
  private final ServerRepository serverRepository;
  private final ServerTimeService serverTimeService;

  @Autowired
  ServerService(
    @NonNull ServerApiMapper serverMapper,
    @NonNull ServerRepository serverRepository,
    @NonNull ServerTimeService serverTimeService
  ) {
    this.serverMapper = serverMapper;
    this.serverRepository = serverRepository;
    this.serverTimeService = serverTimeService;
  }

  /**
   * Lists all servers, ordered by their code.
   *
   * @param includeDeleted if deleted servers should be included.
   * @return the servers, ordered by their code.
   */
  public @NonNull List<Server> listServers(boolean includeDeleted) {
    return this.serverRepository.findAll().stream()
      .filter(server -> includeDeleted || !server.getDeleted())
      .map(this::toServer)
      .toList();
  }

  /**
   * Finds the server with the given id.
   *
   * @param id the id of the server.
   * @return the server with the given id, empty if no such server exists.
   */
  public @NonNull Optional<Server> findServerById(@NonNull UUID id) {
    return this.findServer(server -> server.getId().equals(id));
  }

  /**
   * Finds the server with the given code.
   *
   * @param code the code of the server.
   * @return the server with the given code, empty if no such server exists.
   */
  public @NonNull Optional<Server> findServerByCode(@NonNull String code) {
    return this.findServer(server -> server.getCode().equals(code));
  }

  /**
   * Finds the first server that matches the given filter.
   *
   * @param filter the filter the server must match.
   * @return the first server that matches the given filter, empty if no server matches.
   */
  private @NonNull Optional<Server> findServer(@NonNull Predicate<ServerRecord> filter) {
    return this.serverRepository.findAll().stream().filter(filter).findFirst().map(this::toServer);
  }

  /**
   * Converts the given server record into the api model, combined with the live online state of the server.
   *
   * @param server the server record to convert.
   * @return the api model of the given server.
   */
  private @NonNull Server toServer(@NonNull ServerRecord server) {
    var online = this.serverTimeService.isOnline(server.getId());
    return this.serverMapper.toServer(server, online);
  }
}
