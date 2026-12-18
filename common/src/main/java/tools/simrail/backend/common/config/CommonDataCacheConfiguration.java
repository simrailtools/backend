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

package tools.simrail.backend.common.config;

import java.time.Duration;
import org.jspecify.annotations.NonNull;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.proto.EventBusProto;

/**
 * Configures the data caches that are shared between the collector and the api.
 */
@Configuration(proxyBeanMethods = false)
public final class CommonDataCacheConfiguration {

  /**
   * The cache for the realtime data of the active journeys.
   */
  @Bean(name = "journey_realtime_cache")
  public @NonNull DataCache<EventBusProto.JourneyUpdateFrame> journeyDataCache(
    @NonNull ReactiveRedisConnectionFactory connectionFactory
  ) {
    return new DataCache<>(
      "journey_realtime_cache",
      Duration.ofHours(6),
      connectionFactory,
      EventBusProto.JourneyUpdateFrame.parser(),
      data -> data.getBaseData().getTimestamp(),
      data -> data.getIds().getDataId(),
      data -> data.getIds().getForeignId());
  }

  /**
   * The cache for the data of the online servers.
   */
  @Bean(name = "server_data_cache")
  public @NonNull DataCache<EventBusProto.ServerUpdateFrame> serverDataCache(
    @NonNull ReactiveRedisConnectionFactory connectionFactory
  ) {
    return new DataCache<>(
      "server_data_cache",
      Duration.ofHours(12),
      connectionFactory,
      EventBusProto.ServerUpdateFrame.parser(),
      data -> data.getBaseData().getTimestamp(),
      data -> data.getIds().getDataId(),
      data -> data.getIds().getForeignId());
  }

  /**
   * The cache for the data of the dispatch posts.
   */
  @Bean(name = "dispatch_post_cache")
  public @NonNull DataCache<EventBusProto.DispatchPostUpdateFrame> postDataCache(
    @NonNull ReactiveRedisConnectionFactory connectionFactory
  ) {
    return new DataCache<>(
      "dispatch_post_cache",
      Duration.ofHours(12),
      connectionFactory,
      EventBusProto.DispatchPostUpdateFrame.parser(),
      data -> data.getBaseData().getTimestamp(),
      data -> data.getIds().getDataId(),
      data -> data.getIds().getServerId() + '_' + data.getIds().getForeignId());
  }
}
