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

package tools.simrail.backend.collector.dispatchpost;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Timer;
import io.nats.client.Connection;
import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import tools.simrail.backend.collector.server.PerServerTaskRunner;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.collector.server.SimRailServerService;
import tools.simrail.backend.collector.util.PerServerGauge;
import tools.simrail.backend.collector.util.UserFactory;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.event.EventSubjectFactory;
import tools.simrail.backend.common.proto.EventBusProto;
import tools.simrail.backend.common.util.MonotonicInstantProvider;
import tools.simrail.backend.common.util.UuidV5Factory;
import tools.simrail.backend.external.srpanel.SimRailPanelApiClient;
import tools.simrail.backend.external.srpanel.model.SimRailPanelDispatchPost;

/**
 * Collects the dispatch posts of all servers every 2 seconds. Dispatcher changes are only published to the cache and
 * the event bus, the stored dispatch post data is only written to the database if it changed.
 */
@Component
final class DispatchPostCollectionTask {

  private static final Duration COLLECTION_TIMEOUT = Duration.ofSeconds(30);
  private static final UUID DISPATCH_POST_ID_NAMESPACE = UUID.fromString("07b68676-9816-48ef-bd8a-cf15e3f38f4e");

  private final Connection nats;
  private final SimRailServerService serverService;
  private final UuidV5Factory dispatchPostIdFactory;
  private final SimRailPanelApiClient panelApiClient;
  private final DispatchPostRepository dispatchPostRepository;

  private final Map<UUID, ServerCollectorData> serverCollectorData;
  private final DataCache<EventBusProto.DispatchPostUpdateFrame> dispatchPostDataCache;

  private final PerServerGauge collectedDispatchPostCounter;
  private final Meter.MeterProvider<Timer> collectionDurationTimer;

  @Autowired
  DispatchPostCollectionTask(
    @NonNull Connection nats,
    @NonNull SimRailServerService serverService,
    @NonNull SimRailPanelApiClient panelApiClient,
    @NonNull DispatchPostRepository dispatchPostRepository,
    @NonNull @Qualifier("dispatch_post_cache") DataCache<EventBusProto.DispatchPostUpdateFrame> dispatchPostDataCache,
    @NonNull @Qualifier("dispatch_post_collected") PerServerGauge collectedDispatchPostCounter,
    @Qualifier("dispatch_post_collection_duration") Meter.@NonNull MeterProvider<Timer> collectionDurationTimer
  ) {
    this.nats = nats;
    this.serverService = serverService;
    this.panelApiClient = panelApiClient;
    this.dispatchPostRepository = dispatchPostRepository;
    this.dispatchPostIdFactory = new UuidV5Factory(DISPATCH_POST_ID_NAMESPACE);

    this.dispatchPostDataCache = dispatchPostDataCache;
    this.serverCollectorData = new ConcurrentHashMap<>();

    this.collectionDurationTimer = collectionDurationTimer;
    this.collectedDispatchPostCounter = collectedDispatchPostCounter;
  }

  /**
   * Restores the dispatchers of the dispatch posts from the cache, to only publish actual changes after a restart.
   */
  @PostConstruct
  public void reconstructUpdateHoldersFromCache() {
    this.dispatchPostDataCache.pullCacheFromStorage(); // re-init data cache from underlying storage
    for (var cachedValue : this.dispatchPostDataCache.cachedValuesSnapshot()) {
      var ids = cachedValue.getIds();
      var serverId = UUID.fromString(ids.getServerId());
      var collectorData = this.serverCollectorData.computeIfAbsent(serverId, _ -> new ServerCollectorData());

      var cacheKey = DispatchPostUpdateHolder.createSecondaryCacheKey(ids.getServerId(), ids.getForeignId());
      var updateHolder = new DispatchPostUpdateHolder(UUID.fromString(ids.getDataId()), ids.getForeignId(), cacheKey);
      collectorData.updateHoldersByForeignId.put(ids.getForeignId(), updateHolder);

      var data = cachedValue.getDispatchPostData();
      if (data.hasDispatcher()) {
        updateHolder.dispatcher.forceUpdateValue(data.getDispatcher());
      }
    }
  }

  /**
   * Collects the dispatch posts of all servers in parallel.
   *
   * @throws InterruptedException if interrupted while waiting for the collection of the servers.
   */
  @Scheduled(initialDelay = 0, fixedDelay = 2, timeUnit = TimeUnit.SECONDS, scheduler = "dispatch_post_collect_scheduler")
  public void collectDispatchPostInformation() throws InterruptedException {
    PerServerTaskRunner.runForEachServer(
      "dispatch-post-collector",
      this.serverService.getServers(),
      COLLECTION_TIMEOUT,
      this::collectServerDispatchPosts);
  }

  /**
   * Collects the dispatch posts of the given server and records the duration of the collection.
   *
   * @param server the server to collect the dispatch posts of.
   */
  void collectServerDispatchPosts(@NonNull SimRailServerDescriptor server) {
    this.collectionDurationTimer.withTag("server_code", server.code()).record(() -> this.updateDispatchPosts(server));
  }

  /**
   * Requests the dispatch posts of the given server and applies the changes. Nothing is done if the dispatch posts did
   * not change since the last collection.
   *
   * @param server the server to update the dispatch posts of.
   */
  private void updateDispatchPosts(@NonNull SimRailServerDescriptor server) {
    var collectorData = this.serverCollectorData.computeIfAbsent(server.id(), _ -> new ServerCollectorData());
    var response = this.panelApiClient.getDispatchPosts(server.code(), collectorData.dispatchPostEtag());
    if (response.getStatusCode().isSameCodeAs(HttpStatus.NOT_MODIFIED)) {
      return;
    }

    // the returned list can be empty if, for example, the server is currently down
    var body = response.getBody();
    var dispatchPosts = body == null ? null : body.entries();
    if (dispatchPosts == null || dispatchPosts.isEmpty()) {
      return;
    }

    var dispatchPostsById = new HashMap<UUID, SimRailPanelDispatchPost>();
    for (var dispatchPost : dispatchPosts) {
      var updateHolder = collectorData.updateHoldersByForeignId.computeIfAbsent(
        dispatchPost.id(),
        _ -> this.createUpdateHolder(server, dispatchPost));
      this.updateDispatcher(server, dispatchPost, updateHolder);
      dispatchPostsById.put(updateHolder.id, dispatchPost);
    }

    var existingPostIds = dispatchPosts.stream().map(SimRailPanelDispatchPost::id).collect(Collectors.toSet());
    this.removeVanishedDispatchPosts(server, collectorData, existingPostIds);
    this.dispatchPostRepository.saveDispatchPosts(server.id(), dispatchPostsById);
    this.dispatchPostRepository.markUncontainedDispatchPostsAsDeleted(server.id(), existingPostIds);
    this.collectedDispatchPostCounter.setValue(server, dispatchPosts.size());
    collectorData.updateDispatchPostEtag(response.getHeaders().getETag());
  }

  /**
   * Creates the update holder for a dispatch post that is not yet known.
   *
   * @param server       the server on which the dispatch post is located.
   * @param dispatchPost the dispatch post to create the update holder for.
   * @return the created update holder.
   */
  private @NonNull DispatchPostUpdateHolder createUpdateHolder(
    @NonNull SimRailServerDescriptor server,
    @NonNull SimRailPanelDispatchPost dispatchPost
  ) {
    var postId = this.dispatchPostIdFactory.create(server.foreignId() + dispatchPost.id());
    var cacheKey = DispatchPostUpdateHolder.createSecondaryCacheKey(server.id().toString(), dispatchPost.id());
    return new DispatchPostUpdateHolder(postId, dispatchPost.id(), cacheKey);
  }

  /**
   * Updates the dispatcher of the given dispatch post and publishes an update frame if the dispatcher changed.
   *
   * @param server       the server on which the dispatch post is located.
   * @param dispatchPost the dispatch post data returned by the api.
   * @param updateHolder the update holder of the dispatch post.
   */
  private void updateDispatcher(
    @NonNull SimRailServerDescriptor server,
    @NonNull SimRailPanelDispatchPost dispatchPost,
    @NonNull DispatchPostUpdateHolder updateHolder
  ) {
    var dispatcher = CollectionUtils.firstElement(dispatchPost.dispatchers());
    var dispatchingUser = dispatcher == null ? null : UserFactory.constructUser(
      EventBusProto.UserPlatform.STEAM, dispatcher.steamId(),
      EventBusProto.UserPlatform.XBOX, dispatcher.xboxId());
    updateHolder.dispatcher.updateValue(dispatchingUser);
    if (!updateHolder.fieldGroup.consumeAnyDirty()) {
      return;
    }

    var cachedFrame = this.dispatchPostDataCache.findBySecondaryKey(updateHolder.secondaryCacheKey);
    var updateFrameBuilder = switch (cachedFrame) {
      case EventBusProto.DispatchPostUpdateFrame frame -> frame.toBuilder();
      case null -> {
        var ids = EventBusProto.IdHolder.newBuilder()
          .setDataId(updateHolder.id.toString())
          .setServerId(server.id().toString())
          .setForeignId(updateHolder.foreignId)
          .build();
        yield EventBusProto.DispatchPostUpdateFrame.newBuilder().setIds(ids);
      }
    };

    var dispatchPostDataBuilder = updateFrameBuilder.getDispatchPostData().toBuilder();
    updateHolder.dispatcher.consume(user -> {
      if (user == null) {
        dispatchPostDataBuilder.clearDispatcher();
      } else {
        dispatchPostDataBuilder.setDispatcher(user);
      }
    });

    var baseFrameData = EventBusProto.BaseFrameData.newBuilder()
      .setTimestamp(MonotonicInstantProvider.monotonicTimeMillis())
      .build();
    var updateFrame = updateFrameBuilder
      .setBaseData(baseFrameData)
      .setDispatchPostData(dispatchPostDataBuilder.build())
      .build();
    this.dispatchPostDataCache.setCachedValue(updateFrame);

    var subject = EventSubjectFactory.createDispatchPostUpdateSubjectV1(
      updateFrame.getIds().getServerId(),
      updateFrame.getIds().getDataId());
    this.nats.publish(subject, updateFrame.toByteArray());
  }

  /**
   * Removes the dispatch posts of the given server that are no longer returned by the api from the cache and from the
   * local state, and publishes a removal frame for each of them.
   *
   * @param server          the server whose dispatch posts were collected.
   * @param collectorData   the collection state of the server.
   * @param existingPostIds the SimRail ids of the dispatch posts that were returned by the api.
   */
  private void removeVanishedDispatchPosts(
    @NonNull SimRailServerDescriptor server,
    @NonNull ServerCollectorData collectorData,
    @NonNull Set<String> existingPostIds
  ) {
    var serverId = server.id().toString();
    var existingCacheKeys = existingPostIds.stream()
      .map(postId -> DispatchPostUpdateHolder.createSecondaryCacheKey(serverId, postId))
      .collect(Collectors.toSet());
    var removedPosts = this.dispatchPostDataCache
      .findBySecondaryKeyNotIn(existingCacheKeys)
      .filter(post -> post.getIds().getServerId().equals(serverId))
      .toList();
    for (var removedPost : removedPosts) {
      var postId = removedPost.getIds().getDataId();
      this.dispatchPostDataCache.removeByPrimaryKey(postId);

      var baseFrameData = EventBusProto.BaseFrameData.newBuilder()
        .setTimestamp(MonotonicInstantProvider.monotonicTimeMillis())
        .build();
      var removeFrame = EventBusProto.DispatchPostRemoveFrame.newBuilder()
        .setBaseData(baseFrameData)
        .setPostId(postId)
        .build();
      var subject = EventSubjectFactory.createDispatchPostRemoveSubjectV1(serverId, postId);
      this.nats.publish(subject, removeFrame.toByteArray());
    }

    collectorData.updateHoldersByForeignId.keySet().retainAll(existingPostIds);
  }
}
