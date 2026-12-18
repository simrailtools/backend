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

package tools.simrail.backend.collector.journey.live;

import jakarta.annotation.PostConstruct;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.proto.EventBusProto;

/**
 * Holds the live train state of each server. On startup the state is restored from the journey cache, so that a restart
 * of the collector does not publish all active journeys again.
 */
@Component
final class ServerTrainStateRegistry {

  private final DataCache<EventBusProto.JourneyUpdateFrame> journeyCache;
  private final Map<UUID, ServerTrainState> statesByServerId = new ConcurrentHashMap<>();

  @Autowired
  ServerTrainStateRegistry(
    @NonNull @Qualifier("journey_realtime_cache") DataCache<EventBusProto.JourneyUpdateFrame> journeyCache
  ) {
    this.journeyCache = journeyCache;
  }

  /**
   * Restores the state of the active trains from the journey cache.
   */
  @PostConstruct
  void restoreFromCache() {
    this.journeyCache.pullCacheFromStorage();
    for (var frame : this.journeyCache.cachedValuesSnapshot()) {
      var ids = frame.getIds();
      var runId = UUID.fromString(ids.getForeignId());
      var holder = new TrainUpdateHolder(runId, UUID.fromString(ids.getDataId()));
      var data = frame.getJourneyData();
      holder.speed.forceUpdateValue(data.getSpeed());
      holder.position.forceUpdateValue(data.getPosition());
      if (data.hasDriver()) {
        holder.driver.forceUpdateValue(data.getDriver());
      }
      if (data.hasNextSignal()) {
        holder.nextSignal.forceUpdateValue(data.getNextSignal());
        holder.nextSignalId.forceUpdateValue(data.getNextSignal().getName());
      }

      var state = this.forServer(UUID.fromString(ids.getServerId()));
      state.holdersByRunId.put(runId, holder);
    }
  }

  /**
   * Get the live train state of the given server, creating an empty state if none exists yet.
   *
   * @param serverId the id of the server to get the state of.
   * @return the live train state of the given server.
   */
  @NonNull ServerTrainState forServer(@NonNull UUID serverId) {
    return this.statesByServerId.computeIfAbsent(serverId, _ -> new ServerTrainState());
  }
}
