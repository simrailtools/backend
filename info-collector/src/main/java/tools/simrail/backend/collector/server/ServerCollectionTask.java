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

import io.micrometer.core.instrument.Timer;
import io.nats.client.Connection;
import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.event.EventSubjectFactory;
import tools.simrail.backend.common.proto.EventBusProto;
import tools.simrail.backend.common.scenery.SimRailServerSceneryProvider;
import tools.simrail.backend.common.server.SimRailServerRegion;
import tools.simrail.backend.common.server.SimRailServerScenery;
import tools.simrail.backend.common.util.MongoIdDecodeUtil;
import tools.simrail.backend.common.util.MonotonicInstantProvider;
import tools.simrail.backend.common.util.StringUtils;
import tools.simrail.backend.common.util.UuidV5Factory;
import tools.simrail.backend.database.generated.jooq.tables.records.ServerRecord;
import tools.simrail.backend.external.sraws.SimRailAwsApiClient;
import tools.simrail.backend.external.srpanel.SimRailPanelApiClient;
import tools.simrail.backend.external.srpanel.model.SimRailPanelServer;

/**
 * Collects the official SimRail servers every 30 seconds. The live state of the servers is published to the cache and
 * the event bus, the stored server data is only written to the database if it changed.
 */
@Service
public class ServerCollectionTask implements SimRailServerService {

  private static final int TIME_REQUESTS_BEFORE_PAUSE = 5;
  private static final Duration TIME_REQUEST_PAUSE = Duration.ofSeconds(1);
  private static final UUID SERVER_ID_NAMESPACE = UUID.fromString("8fb462f5-82ab-4096-8538-fff7a96a0094");

  private static final Logger LOGGER = LoggerFactory.getLogger(ServerCollectionTask.class);

  private final Connection nats;
  private final Timer collectionDurationTimer;
  private final UuidV5Factory serverIdFactory;
  private final SimRailAwsApiClient awsApiClient;
  private final SimRailPanelApiClient panelApiClient;
  private final ServerRepository serverRepository;
  private final SimRailServerSceneryProvider sceneryProvider;

  private final Map<String, ServerUpdateHolder> updateHoldersByForeignId;
  private final DataCache<EventBusProto.ServerUpdateFrame> serverDataCache;

  private long collectionRuns;
  private volatile List<SimRailServerDescriptor> collectedServers = List.of();

  @Autowired
  ServerCollectionTask(
    @NonNull Connection nats,
    @NonNull SimRailAwsApiClient awsApiClient,
    @NonNull SimRailPanelApiClient panelApiClient,
    @NonNull ServerRepository serverRepository,
    @NonNull SimRailServerSceneryProvider sceneryProvider,
    @NonNull @Qualifier("server_collect_seconds") Timer collectionDurationTimer,
    @NonNull @Qualifier("server_data_cache") DataCache<EventBusProto.ServerUpdateFrame> serverDataCache
  ) {
    this.nats = nats;
    this.awsApiClient = awsApiClient;
    this.panelApiClient = panelApiClient;
    this.serverRepository = serverRepository;
    this.sceneryProvider = sceneryProvider;
    this.serverDataCache = serverDataCache;
    this.collectionDurationTimer = collectionDurationTimer;

    this.serverIdFactory = new UuidV5Factory(SERVER_ID_NAMESPACE);
    this.updateHoldersByForeignId = new ConcurrentHashMap<>();
  }

  /**
   * Creates the database record of the given server.
   *
   * @param server       the server data returned by the api.
   * @param updateHolder the update holder of the server.
   * @param now          the current time, used as the update time of the record.
   * @return the database record of the given server.
   */
  private static @NonNull ServerRecord createServerRecord(
    @NonNull SimRailPanelServer server,
    @NonNull ServerUpdateHolder updateHolder,
    @NonNull Instant now
  ) {
    var region = switch (server.region()) {
      case ASIA -> SimRailServerRegion.ASIA;
      case EUROPE -> SimRailServerRegion.EUROPE;
      case US_NORTH -> SimRailServerRegion.US_NORTH;
    };
    var sortedTags = updateHolder.tags.currentValue().stream().sorted().toList();
    var registeredSince = MongoIdDecodeUtil.parseMongoId(updateHolder.foreignId);
    var utcOffsetHours = ServerTimeUtil.convertToHours(updateHolder.utcOffsetSeconds.currentValue());
    return new ServerRecord(
      updateHolder.id,
      updateHolder.foreignId,
      server.code(),
      region,
      utcOffsetHours,
      updateHolder.spokenLanguage.currentValue(),
      updateHolder.scenery.currentValue(),
      sortedTags,
      false,
      registeredSince,
      now);
  }

  /**
   * Restores the live state of the servers from the cache, to only publish actual changes after a restart.
   */
  @PostConstruct
  public void reconstructUpdateHoldersFromCache() {
    this.serverDataCache.pullCacheFromStorage();
    for (var cachedValue : this.serverDataCache.cachedValuesSnapshot()) {
      var ids = cachedValue.getIds();
      var updateHolder = new ServerUpdateHolder(UUID.fromString(ids.getServerId()), ids.getForeignId());
      this.updateHoldersByForeignId.put(ids.getForeignId(), updateHolder);

      var data = cachedValue.getServerData();
      updateHolder.online.forceUpdateValue(data.getOnline());
      updateHolder.utcOffsetSeconds.forceUpdateValue(data.getUtcOffsetSeconds());
      updateHolder.tags.forceUpdateValue(new HashSet<>(data.getTagsList()));
      updateHolder.scenery.forceUpdateValue(StringUtils.decodeEnum(data.getScenery(), SimRailServerScenery.FULL));
      if (data.hasSpokenLanguage()) {
        updateHolder.spokenLanguage.forceUpdateValue(data.getSpokenLanguage());
      }
    }
  }

  /**
   * Collects the information of all SimRail servers every 30 seconds.
   */
  @Scheduled(initialDelay = 0, fixedRate = 30, timeUnit = TimeUnit.SECONDS, scheduler = "server_collect_scheduler")
  public void collectServerInformation() {
    try {
      this.collectionDurationTimer.record(this::collectServers);
    } catch (RestClientException exception) {
      LOGGER.warn("Unable to collect the SimRail servers: {}", exception.toString());
    }
  }

  /**
   * Collects the information of all SimRail servers and publishes the changes.
   */
  private void collectServers() {
    // the time offset of a server rarely changes, it's only collected on every second run (every 60 seconds)
    var collectTimeOffsets = this.collectionRuns++ % 2 == 0;

    var response = this.panelApiClient.getServers();
    var servers = response.entries();
    if (!response.success() || servers == null || servers.isEmpty()) {
      return;
    }

    var now = Instant.now();
    var timeRequests = 0;
    var serverRecords = new ArrayList<ServerRecord>();
    var descriptors = new ArrayList<SimRailServerDescriptor>();
    for (var server : servers) {
      var knownUpdateHolder = this.updateHoldersByForeignId.get(server.id());
      var updateHolder = knownUpdateHolder == null ? this.registerUpdateHolder(server) : knownUpdateHolder;
      this.updateServerDetails(server, updateHolder);
      if (collectTimeOffsets || knownUpdateHolder == null) {
        this.updateUtcOffset(server, updateHolder);
        timeRequests++;
        if (timeRequests % TIME_REQUESTS_BEFORE_PAUSE == 0) {
          try {
            Thread.sleep(TIME_REQUEST_PAUSE);
          } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
            return;
          }
        }
      }

      this.publishUpdateIfChanged(updateHolder);
      serverRecords.add(createServerRecord(server, updateHolder, now));
      descriptors.add(new SimRailServerDescriptor(
        updateHolder.id,
        updateHolder.foreignId,
        server.code(),
        updateHolder.utcOffsetSeconds.currentValue()));
    }

    // the servers must be stored before they are handed out, as other tables reference them
    var collectedServerIds = descriptors.stream().map(SimRailServerDescriptor::id).collect(Collectors.toSet());
    this.serverRepository.saveServers(serverRecords);
    this.serverRepository.markUncontainedServersAsDeleted(collectedServerIds);

    var collectedForeignIds = descriptors.stream().map(SimRailServerDescriptor::foreignId).collect(Collectors.toSet());
    this.removeVanishedServers(collectedForeignIds);
    this.collectedServers = List.copyOf(descriptors);
  }

  /**
   * Creates and registers the update holder for a server that is not yet known.
   *
   * @param server the server to create the update holder for.
   * @return the created update holder.
   */
  private @NonNull ServerUpdateHolder registerUpdateHolder(@NonNull SimRailPanelServer server) {
    var serverId = this.serverIdFactory.create(server.id());
    var updateHolder = new ServerUpdateHolder(serverId, server.id());
    this.updateHoldersByForeignId.put(server.id(), updateHolder);
    return updateHolder;
  }

  /**
   * Updates the online state, scenery, spoken language and tags of the given server.
   *
   * @param server       the server data returned by the api.
   * @param updateHolder the update holder of the server.
   */
  private void updateServerDetails(@NonNull SimRailPanelServer server, @NonNull ServerUpdateHolder updateHolder) {
    updateHolder.online.updateValue(server.online());

    var scenery = this.sceneryProvider
      .findSceneryByServerId(server.id())
      .orElse(SimRailServerScenery.WARSAW_KATOWICE_KRAKOW);
    updateHolder.scenery.updateValue(scenery);

    var nameDetails = ServerNameParser.parse(server.code(), server.name());
    updateHolder.spokenLanguage.updateValue(nameDetails.spokenLanguage());
    updateHolder.tags.updateValue(nameDetails.tags());
  }

  /**
   * Requests the current time of the given server to update the offset of the server time from UTC. If the request
   * fails, the previously known offset is kept.
   *
   * @param server       the server to update the time offset of.
   * @param updateHolder the update holder of the server.
   */
  private void updateUtcOffset(@NonNull SimRailPanelServer server, @NonNull ServerUpdateHolder updateHolder) {
    try {
      var serverTimeResponse = this.awsApiClient.getServerTimeMillis(server.code());
      var utcOffsetSeconds = ServerTimeUtil.calculateTimezoneOffsetSeconds(serverTimeResponse);
      if (utcOffsetSeconds != null) {
        updateHolder.utcOffsetSeconds.updateValue(utcOffsetSeconds);
      }
    } catch (RestClientException | IllegalArgumentException exception) {
      LOGGER.warn("Unable to collect the time of server {}: {}", server.code(), exception.toString());
    }
  }

  /**
   * Updates the cached server data and publishes an update frame if any live field of the given server changed.
   *
   * @param updateHolder the update holder of the server.
   */
  private void publishUpdateIfChanged(@NonNull ServerUpdateHolder updateHolder) {
    if (!updateHolder.fieldGroup.consumeAnyDirty()) {
      return;
    }

    var cachedFrame = this.serverDataCache.findBySecondaryKey(updateHolder.foreignId);
    var updateFrameBuilder = switch (cachedFrame) {
      case EventBusProto.ServerUpdateFrame frame -> frame.toBuilder();
      case null -> {
        var serverId = updateHolder.id.toString();
        var ids = EventBusProto.IdHolder.newBuilder()
          .setDataId(serverId)
          .setServerId(serverId)
          .setForeignId(updateHolder.foreignId)
          .build();
        yield EventBusProto.ServerUpdateFrame.newBuilder().setIds(ids);
      }
    };

    // apply the changed fields to the server data
    var serverDataBuilder = updateFrameBuilder.getServerData().toBuilder();
    updateHolder.online.consume(serverDataBuilder::setOnline);
    updateHolder.utcOffsetSeconds.consume(serverDataBuilder::setUtcOffsetSeconds);
    updateHolder.tags.consume(tags -> serverDataBuilder.clearTags().addAllTags(tags));
    updateHolder.scenery.consume(scenery -> serverDataBuilder.setScenery(scenery.name()));
    updateHolder.spokenLanguage.consume(language -> {
      if (language == null) {
        serverDataBuilder.clearSpokenLanguage();
      } else {
        serverDataBuilder.setSpokenLanguage(language);
      }
    });

    var baseFrameData = EventBusProto.BaseFrameData.newBuilder()
      .setTimestamp(MonotonicInstantProvider.monotonicTimeMillis())
      .build();
    var updateFrame = updateFrameBuilder
      .setBaseData(baseFrameData)
      .setServerData(serverDataBuilder.build())
      .build();
    this.serverDataCache.setCachedValue(updateFrame);

    var subject = EventSubjectFactory.createServerUpdateSubjectV1(updateFrame.getIds().getServerId());
    this.nats.publish(subject, updateFrame.toByteArray());
  }

  /**
   * Removes the servers that are no longer returned by the api from the cache and from the local state, and publishes a
   * removal frame for each of them.
   *
   * @param collectedForeignIds the SimRail ids of the servers that were returned by the api.
   */
  private void removeVanishedServers(@NonNull Set<String> collectedForeignIds) {
    this.serverDataCache.findBySecondaryKeyNotIn(collectedForeignIds).forEach(cached -> {
      var serverId = cached.getIds().getServerId();
      this.serverDataCache.removeByPrimaryKey(cached.getIds().getDataId());

      var baseFrameData = EventBusProto.BaseFrameData.newBuilder()
        .setTimestamp(MonotonicInstantProvider.monotonicTimeMillis())
        .build();
      var serverRemoveFrame = EventBusProto.ServerRemoveFrame.newBuilder()
        .setBaseData(baseFrameData)
        .setServerId(serverId)
        .build();
      var subject = EventSubjectFactory.createServerRemoveSubjectV1(serverId);
      this.nats.publish(subject, serverRemoveFrame.toByteArray());
    });
    this.updateHoldersByForeignId.keySet().retainAll(collectedForeignIds);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull List<SimRailServerDescriptor> getServers() {
    return this.collectedServers;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull Optional<SimRailServerDescriptor> findServerByCode(@NonNull String code) {
    return this.collectedServers.stream().filter(server -> server.code().equals(code)).findFirst();
  }
}
