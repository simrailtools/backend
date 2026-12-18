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

package tools.simrail.backend.api.journey;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.proto.EventBusProto;

/**
 * Provides the journeys that are currently driving and their live data, read from the journey realtime cache.
 */
@Component
public final class ActiveJourneyLookup {

  private final DataCache<EventBusProto.JourneyUpdateFrame> journeyCache;

  @Autowired
  ActiveJourneyLookup(
    @NonNull @Qualifier("journey_realtime_cache") DataCache<EventBusProto.JourneyUpdateFrame> journeyCache
  ) {
    this.journeyCache = journeyCache;
  }

  /**
   * Get the time when the given live data frame was created.
   *
   * @param frame the live data frame.
   * @return the time when the given frame was created.
   */
  public static @NonNull Instant frameTime(EventBusProto.@NonNull JourneyUpdateFrame frame) {
    return Instant.ofEpochMilli(frame.getBaseData().getTimestamp());
  }

  /**
   * Finds the live data of the journey with the given id.
   *
   * @param journeyId the id of the journey.
   * @return an optional holding the live data of the journey, empty if the journey is not driving.
   */
  public @NonNull Optional<EventBusProto.JourneyUpdateFrame> findByJourneyId(@NonNull UUID journeyId) {
    return Optional.ofNullable(this.journeyCache.findByPrimaryKey(journeyId.toString()));
  }

  /**
   * Finds the live data of all journeys that are currently driving on the given server.
   *
   * @param serverId the id of the server.
   * @return the live data of the journeys driving on the given server, by journey id.
   */
  public @NonNull Map<UUID, EventBusProto.JourneyUpdateFrame> findByServerId(@NonNull UUID serverId) {
    var serverIdString = serverId.toString();
    return this.journeyCache.cachedValuesSnapshot()
      .stream()
      .filter(frame -> frame.getIds().getServerId().equals(serverIdString))
      .collect(Collectors.toMap(frame -> UUID.fromString(frame.getIds().getDataId()), Function.identity()));
  }
}
