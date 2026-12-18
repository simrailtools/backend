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

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.proto.EventBusProto;

/**
 * Provides the live state of servers (online state and current time) from the server data published by the collector.
 */
@Service
public final class ServerTimeService {

  private final DataCache<EventBusProto.ServerUpdateFrame> serverDataCache;

  @Autowired
  ServerTimeService(
    @NonNull @Qualifier("server_data_cache") DataCache<EventBusProto.ServerUpdateFrame> serverDataCache
  ) {
    this.serverDataCache = serverDataCache;
  }

  /**
   * Get the current time of the server with the given id. The time is in the local time of the server, truncated to
   * seconds.
   *
   * @param serverId the id of the server to get the current time of.
   * @return the current time of the server, empty if the server is unknown.
   */
  public @NonNull Optional<LocalDateTime> findCurrentServerTime(@NonNull UUID serverId) {
    var serverData = this.findServerData(serverId);
    if (serverData == null) {
      return Optional.empty();
    }

    var utcOffsetSeconds = serverData.getUtcOffsetSeconds();
    var currentServerTime = LocalDateTime.now(ZoneOffset.UTC)
      .plusSeconds(utcOffsetSeconds)
      .truncatedTo(ChronoUnit.SECONDS);
    return Optional.of(currentServerTime);
  }

  /**
   * Get if the server with the given id was online during the last data collection.
   *
   * @param serverId the id of the server to check.
   * @return true if the server is online, false if it is offline or unknown.
   */
  public boolean isOnline(@NonNull UUID serverId) {
    var serverData = this.findServerData(serverId);
    return serverData != null && serverData.getOnline();
  }

  /**
   * Get the live data of the server with the given id.
   *
   * @param serverId the id of the server to get the live data of.
   * @return the live data of the server, null if the server is unknown.
   */
  private EventBusProto.@Nullable ServerData findServerData(@NonNull UUID serverId) {
    var updateFrame = this.serverDataCache.findByPrimaryKey(serverId.toString());
    return updateFrame == null ? null : updateFrame.getServerData();
  }
}
