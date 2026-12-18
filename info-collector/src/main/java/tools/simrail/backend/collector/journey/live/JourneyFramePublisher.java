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

import io.nats.client.Connection;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.event.EventSubjectFactory;
import tools.simrail.backend.common.proto.EventBusProto;
import tools.simrail.backend.common.util.MonotonicInstantProvider;

/**
 * Publishes the live data of journeys: stores it in the journey cache and sends the frames to the event bus.
 */
@Component
final class JourneyFramePublisher {

  private final Connection natsConnection;
  private final DataCache<EventBusProto.JourneyUpdateFrame> journeyCache;

  @Autowired
  JourneyFramePublisher(
    @NonNull Connection natsConnection,
    @NonNull @Qualifier("journey_realtime_cache") DataCache<EventBusProto.JourneyUpdateFrame> journeyCache
  ) {
    this.natsConnection = natsConnection;
    this.journeyCache = journeyCache;
  }

  /**
   * Creates the base data for a frame that is sent now.
   *
   * @return the base data for a frame that is sent now.
   */
  static EventBusProto.@NonNull BaseFrameData currentBaseData() {
    return EventBusProto.BaseFrameData.newBuilder()
      .setTimestamp(MonotonicInstantProvider.monotonicTimeMillis())
      .build();
  }

  /**
   * Stores and publishes the given journey update frame.
   *
   * @param frame the update frame to publish.
   */
  void publishUpdate(EventBusProto.@NonNull JourneyUpdateFrame frame) {
    this.journeyCache.setCachedValue(frame);
    var ids = frame.getIds();
    var subject = EventSubjectFactory.createJourneyUpdateSubjectV1(ids.getServerId(), ids.getDataId());
    this.natsConnection.publish(subject, frame.toByteArray());
  }

  /**
   * Removes the given journey from the cache and publishes its removal.
   *
   * @param serverId  the id of the server on which the journey was active.
   * @param journeyId the id of the journey that is no longer active.
   */
  void publishRemoval(@NonNull UUID serverId, @NonNull UUID journeyId) {
    var journeyIdString = journeyId.toString();
    this.journeyCache.removeByPrimaryKey(journeyIdString);

    var removeFrame = EventBusProto.JourneyRemoveFrame.newBuilder()
      .setBaseData(currentBaseData())
      .setJourneyId(journeyIdString)
      .build();
    var subject = EventSubjectFactory.createJourneyRemoveSubjectV1(serverId.toString(), journeyIdString);
    this.natsConnection.publish(subject, removeFrame.toByteArray());
  }
}
