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

package tools.simrail.backend.api.support;

import com.google.protobuf.MessageLite;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Qualifier;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.proto.EventBusProto;
import tools.simrail.backend.common.server.SimRailServerRegion;
import tools.simrail.backend.common.server.SimRailServerScenery;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.records.DispatchPostRecord;
import tools.simrail.backend.database.generated.jooq.tables.records.ServerRecord;

public class TestDataFactory {

  public static final int UTC_OFFSET_HOURS = 1;
  public static final Instant UPDATED_TIME = Instant.parse("2026-12-01T10:00:00Z");
  public static final Instant REGISTERED_TIME = Instant.parse("2026-01-01T10:00:00Z");
  public static final UUID DEFAULT_POINT_ID = UUID.fromString("9474d33a-1f42-4e1e-8bf8-84258e4e3dfa");

  private final DSLContext dsl;
  private final DataCache<EventBusProto.ServerUpdateFrame> serverDataCache;
  private final DataCache<EventBusProto.JourneyUpdateFrame> journeyDataCache;
  private final DataCache<EventBusProto.DispatchPostUpdateFrame> dispatchPostDataCache;

  private final AtomicLong frameTimestamp = new AtomicLong(System.currentTimeMillis());

  TestDataFactory(
    DSLContext dsl,
    @Qualifier("server_data_cache") DataCache<EventBusProto.ServerUpdateFrame> serverDataCache,
    @Qualifier("journey_realtime_cache") DataCache<EventBusProto.JourneyUpdateFrame> journeyDataCache,
    @Qualifier("dispatch_post_cache") DataCache<EventBusProto.DispatchPostUpdateFrame> dispatchPostDataCache
  ) {
    this.dsl = dsl;
    this.serverDataCache = serverDataCache;
    this.journeyDataCache = journeyDataCache;
    this.dispatchPostDataCache = dispatchPostDataCache;
  }

  private static String randomForeignId() {
    var bytes = new byte[12];
    ThreadLocalRandom.current().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  private static <T extends MessageLite> void clear(DataCache<T> dataCache, Function<T, String> primaryKeyExtractor) {
    for (var value : dataCache.cachedValuesSnapshot()) {
      dataCache.removeByPrimaryKey(primaryKeyExtractor.apply(value));
    }
  }

  public ServerRecord createServer(String code) {
    return this.insertServer(code, false);
  }

  public ServerRecord createDeletedServer(String code) {
    return this.insertServer(code, true);
  }

  public void markServerOnline(ServerRecord server) {
    this.storeServerData(server, true);
  }

  public DispatchPostRecord createDispatchPost(ServerRecord server, String name) {
    return this.createDispatchPost(server, name, DEFAULT_POINT_ID, 3, false);
  }

  public DispatchPostRecord createDispatchPost(
    ServerRecord server,
    String name,
    UUID pointId,
    int difficulty,
    boolean deleted
  ) {
    var post = this.dsl.newRecord(Tables.DISPATCH_POST)
      .setId(UUID.randomUUID())
      .setServerId(server.getId())
      .setForeignId(randomForeignId())
      .setPointId(pointId)
      .setName(name)
      .setDifficultyLevel(difficulty)
      .setPosLatitude(50.2576071)
      .setPosLongitude(19.0171456)
      .setImageUrls(List.of("https://static.simrail.eu/dispatch-posts/" + name + ".jpg"))
      .setDeleted(deleted)
      .setRegisteredSince(REGISTERED_TIME)
      .setUpdatedAt(UPDATED_TIME);
    post.store();
    return post;
  }

  public void setDispatcher(DispatchPostRecord post, String steamId) {
    var dispatcher = EventBusProto.User.newBuilder()
      .setId(steamId)
      .setPlatform(EventBusProto.UserPlatform.STEAM)
      .build();
    var updateFrame = EventBusProto.DispatchPostUpdateFrame.newBuilder()
      .setBaseData(this.nextBaseFrameData())
      .setIds(this.ids(post.getId(), post.getServerId(), post.getForeignId()))
      .setDispatchPostData(EventBusProto.DispatchPostData.newBuilder().setDispatcher(dispatcher))
      .build();
    this.dispatchPostDataCache.updateLocalValue(updateFrame);
  }

  public void resetLiveData() {
    clear(this.serverDataCache, frame -> frame.getIds().getDataId());
    clear(this.journeyDataCache, frame -> frame.getIds().getDataId());
    clear(this.dispatchPostDataCache, frame -> frame.getIds().getDataId());
  }

  private ServerRecord insertServer(String code, boolean deleted) {
    var server = this.dsl.newRecord(Tables.SERVER)
      .setId(UUID.randomUUID())
      .setForeignId(randomForeignId())
      .setCode(code)
      .setRegion(SimRailServerRegion.EUROPE)
      .setUtcOffsetHours(UTC_OFFSET_HOURS)
      .setLanguage(null)
      .setScenery(SimRailServerScenery.FULL)
      .setTags(List.of())
      .setDeleted(deleted)
      .setRegisteredSince(REGISTERED_TIME)
      .setUpdatedAt(UPDATED_TIME);
    server.store();
    return server;
  }

  private void storeServerData(ServerRecord server, boolean online) {
    var serverData = EventBusProto.ServerData.newBuilder()
      .setOnline(online)
      .setScenery(server.getScenery().name())
      .setUtcOffsetSeconds(server.getUtcOffsetHours() * 3600L)
      .addAllTags(server.getTags());
    var updateFrame = EventBusProto.ServerUpdateFrame.newBuilder()
      .setBaseData(this.nextBaseFrameData())
      .setIds(this.ids(server.getId(), server.getId(), server.getForeignId()))
      .setServerData(serverData)
      .build();
    this.serverDataCache.updateLocalValue(updateFrame);
  }

  private EventBusProto.BaseFrameData nextBaseFrameData() {
    return EventBusProto.BaseFrameData.newBuilder().setTimestamp(this.frameTimestamp.incrementAndGet()).build();
  }

  private EventBusProto.IdHolder ids(UUID dataId, UUID serverId, String foreignId) {
    return EventBusProto.IdHolder.newBuilder()
      .setDataId(dataId.toString())
      .setServerId(serverId.toString())
      .setForeignId(foreignId)
      .build();
  }
}
