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

package tools.simrail.backend.api.cache;

import com.google.protobuf.MessageLite;
import com.google.protobuf.Parser;
import io.nats.client.Connection;
import java.util.function.Function;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.event.EventSubjectFactory;
import tools.simrail.backend.common.proto.EventBusProto;

/**
 * Keeps the local live data caches in sync with the collector. On startup each cache is hydrated from Valkey, afterward
 * it is updated from the update and removal frames that the collector publishes via nats.
 */
@Component
final class CacheSubscriptionHandler implements ApplicationListener<ApplicationReadyEvent> {

  private static final Logger LOGGER = LoggerFactory.getLogger(CacheSubscriptionHandler.class);

  private final Connection connection;
  private final DataCache<EventBusProto.ServerUpdateFrame> serverDataCache;
  private final DataCache<EventBusProto.JourneyUpdateFrame> journeyDataCache;
  private final DataCache<EventBusProto.DispatchPostUpdateFrame> dispatchPostDataCache;

  @Autowired
  CacheSubscriptionHandler(
    @NonNull Connection connection,
    @NonNull @Qualifier("server_data_cache") DataCache<EventBusProto.ServerUpdateFrame> serverDataCache,
    @NonNull @Qualifier("journey_realtime_cache") DataCache<EventBusProto.JourneyUpdateFrame> journeyDataCache,
    @NonNull @Qualifier("dispatch_post_cache") DataCache<EventBusProto.DispatchPostUpdateFrame> dispatchPostDataCache
  ) {
    this.connection = connection;
    this.serverDataCache = serverDataCache;
    this.journeyDataCache = journeyDataCache;
    this.dispatchPostDataCache = dispatchPostDataCache;
  }

  @Override
  public void onApplicationEvent(@NonNull ApplicationReadyEvent event) {
    this.subscribeToCacheUpdates(
      this.serverDataCache,
      EventSubjectFactory.createServerUpdateSubjectV1("*"),
      EventSubjectFactory.createServerRemoveSubjectV1("*"),
      EventBusProto.ServerRemoveFrame.parser(),
      EventBusProto.ServerRemoveFrame::getServerId);
    this.subscribeToCacheUpdates(
      this.journeyDataCache,
      EventSubjectFactory.createJourneyUpdateSubjectV1("*", "*"),
      EventSubjectFactory.createJourneyRemoveSubjectV1("*", "*"),
      EventBusProto.JourneyRemoveFrame.parser(),
      EventBusProto.JourneyRemoveFrame::getJourneyId);
    this.subscribeToCacheUpdates(
      this.dispatchPostDataCache,
      EventSubjectFactory.createDispatchPostUpdateSubjectV1("*", "*"),
      EventSubjectFactory.createDispatchPostRemoveSubjectV1("*", "*"),
      EventBusProto.DispatchPostRemoveFrame.parser(),
      EventBusProto.DispatchPostRemoveFrame::getPostId);
  }

  /**
   * Hydrates the given cache from Valkey and subscribes it to the update and removal frames of its data.
   *
   * @param dataCache           the cache to keep in sync.
   * @param updateSubject       the subject on which the update frames are published.
   * @param removeSubject       the subject on which the removal frames are published.
   * @param removeFrameParser   the parser for the removal frames.
   * @param removedKeyExtractor extracts the primary key of the removed data from a removal frame.
   * @param <T>                 the type of the cached data.
   * @param <R>                 the type of the removal frames.
   */
  private <T extends MessageLite, R extends MessageLite> void subscribeToCacheUpdates(
    @NonNull DataCache<T> dataCache,
    @NonNull String updateSubject,
    @NonNull String removeSubject,
    @NonNull Parser<R> removeFrameParser,
    @NonNull Function<R, String> removedKeyExtractor
  ) {
    // hydrate before subscribing, updates received afterward are newer than the hydrated data
    dataCache.pullCacheFromStorage();

    var dispatcher = this.connection.createDispatcher();
    dispatcher.subscribe(updateSubject, message -> {
      try {
        var updateFrame = dataCache.getMessageParser().parseFrom(message.getData());
        dataCache.updateLocalValue(updateFrame);
      } catch (Exception exception) {
        LOGGER.warn("Failed to handle cache update frame (subject: {})", message.getSubject(), exception);
      }
    });
    dispatcher.subscribe(removeSubject, message -> {
      try {
        var removeFrame = removeFrameParser.parseFrom(message.getData());
        dataCache.removeLocallyByPrimaryKey(removedKeyExtractor.apply(removeFrame));
      } catch (Exception exception) {
        LOGGER.warn("Failed to handle cache removal frame (subject: {})", message.getSubject(), exception);
      }
    });

    LOGGER.info("Hydrated and subscribed to updates of cache {}", dataCache.getName());
  }
}
