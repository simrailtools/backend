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

import com.github.tomakehurst.wiremock.client.WireMock;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.collector.support.CollectorIntegrationTest;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.event.EventSubjectFactory;
import tools.simrail.backend.common.proto.EventBusProto;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.records.DispatchPostRecord;

class DispatchPostCollectionTaskIntegrationTest extends CollectorIntegrationTest {

  private static final String BABY_ID = "6978e5ce5a2d792511278eeb";
  private static final String DABROWA_GORNICZA_ID = "6408760173983b991bbfcedb";

  @Autowired
  private DispatchPostCollectionTask collectionTask;
  @Autowired
  @Qualifier("dispatch_post_cache")
  private DataCache<EventBusProto.DispatchPostUpdateFrame> dispatchPostCache;

  private SimRailServerDescriptor server;

  private static String dispatchPostsResponse(boolean withDispatchers, String... excludedPostIds) throws IOException {
    var excluded = List.of(excludedPostIds);
    var fixture = new ClassPathResource("fixtures/dispatchpost/stations-open.json").getContentAsByteArray();
    var response = (ObjectNode) new JsonMapper().readTree(fixture);
    var posts = response.withArray("data");
    for (var index = posts.size() - 1; index >= 0; index--) {
      var post = (ObjectNode) posts.get(index);
      if (excluded.contains(post.path("id").asString())) {
        posts.remove(index);
      } else if (!withDispatchers) {
        post.putArray("DispatchedBy");
      }
    }
    return response.put("count", posts.size()).toString();
  }

  @BeforeEach
  void createTestServer() {
    this.server = this.createServer();
  }

  private void stubDispatchPosts(String body, String etag) {
    this.simrailMock.stubFor(WireMock.get(WireMock.urlPathEqualTo("/stations-open"))
      .withQueryParam("serverCode", WireMock.equalTo(this.server.code()))
      .willReturn(WireMock.okJson(body).withHeader("ETag", etag)));
  }

  private void collect() {
    this.collectionTask.collectServerDispatchPosts(this.server);
  }

  private Map<UUID, Instant> updateTimesById() {
    return this.dsl.select(Tables.DISPATCH_POST.ID, Tables.DISPATCH_POST.UPDATED_AT)
      .from(Tables.DISPATCH_POST)
      .fetchMap(Tables.DISPATCH_POST.ID, Tables.DISPATCH_POST.UPDATED_AT);
  }

  @Test
  void collectedDispatchPostsAreStored() throws Exception {
    this.stubDispatchPosts(dispatchPostsResponse(true), "W/\"1\"");
    this.collect();

    var posts = this.dsl.selectFrom(Tables.DISPATCH_POST).orderBy(Tables.DISPATCH_POST.NAME).fetch();
    Assertions.assertThat(posts)
      .extracting(DispatchPostRecord::getName)
      .containsExactly("Baby", "Będzin", "Bełchów", "Bukowno", "Dąbrowa Górnicza");
    Assertions.assertThat(posts).allSatisfy(post -> {
      Assertions.assertThat(post.getServerId()).isEqualTo(this.server.id());
      Assertions.assertThat(post.getDeleted()).isFalse();
    });

    var dabrowaGornicza = posts.getLast();
    Assertions.assertThat(dabrowaGornicza.getForeignId()).isEqualTo(DABROWA_GORNICZA_ID);
    Assertions.assertThat(dabrowaGornicza.getPointId())
      .isEqualTo(UUID.fromString("a0f057b4-3a29-4bde-a868-b80c5eeb3abb"));
    Assertions.assertThat(dabrowaGornicza.getDifficultyLevel()).isEqualTo(1);
    Assertions.assertThat(dabrowaGornicza.getPosLatitude()).isEqualTo(50.32981872558594);
    Assertions.assertThat(dabrowaGornicza.getPosLongitude()).isEqualTo(19.18648910522461);
    Assertions.assertThat(dabrowaGornicza.getRegisteredSince()).isEqualTo(Instant.parse("2023-03-08T11:48:17Z"));
    Assertions.assertThat(dabrowaGornicza.getImageUrls()).containsExactly(
      "https://api.simrail.eu:8083/Thumbnails/Stations/dg1m.jpg",
      "https://api.simrail.eu:8083/Thumbnails/Stations/dg2.jpg",
      "https://api.simrail.eu:8083/Thumbnails/Stations/dg3.jpg");

    var baby = posts.getFirst();
    Assertions.assertThat(baby.getForeignId()).isEqualTo(BABY_ID);
    Assertions.assertThat(baby.getPosLatitude()).isEqualTo(51.538282);
    Assertions.assertThat(baby.getPosLongitude()).isEqualTo(19.717187);
  }

  @Test
  void dispatcherChangeIsOnlyPublished() throws Exception {
    this.stubDispatchPosts(dispatchPostsResponse(false), "W/\"1\"");
    this.collect();
    var post = this.dsl.selectFrom(Tables.DISPATCH_POST)
      .where(Tables.DISPATCH_POST.FOREIGN_ID.eq(DABROWA_GORNICZA_ID))
      .fetchSingle();
    var updateTimes = this.updateTimesById();
    var cacheKey = DispatchPostUpdateHolder.createSecondaryCacheKey(this.server.id().toString(), DABROWA_GORNICZA_ID);
    var subject = EventSubjectFactory.createDispatchPostUpdateSubjectV1(
      this.server.id().toString(),
      post.getId().toString());

    try (var eventBus = this.openEventBusConnection()) {
      var subscription = eventBus.subscribe(subject);
      eventBus.flush(Duration.ofSeconds(5));

      // a player starts to dispatch the post
      this.stubDispatchPosts(dispatchPostsResponse(true), "W/\"2\"");
      this.collect();

      var dispatchedMessage = subscription.nextMessage(Duration.ofSeconds(5));
      Assertions.assertThat(dispatchedMessage).isNotNull();
      var dispatchedFrame = EventBusProto.DispatchPostUpdateFrame.parseFrom(dispatchedMessage.getData());
      Assertions.assertThat(dispatchedFrame.getIds().getDataId()).isEqualTo(post.getId().toString());
      Assertions.assertThat(dispatchedFrame.getDispatchPostData().getDispatcher().getId())
        .isEqualTo("76561198056123800");
      Assertions.assertThat(this.dispatchPostCache.findBySecondaryKey(cacheKey)).isEqualTo(dispatchedFrame);

      // the player stops to dispatch the post
      this.stubDispatchPosts(dispatchPostsResponse(false), "W/\"3\"");
      this.collect();

      var releasedMessage = subscription.nextMessage(Duration.ofSeconds(5));
      Assertions.assertThat(releasedMessage).isNotNull();
      var releasedFrame = EventBusProto.DispatchPostUpdateFrame.parseFrom(releasedMessage.getData());
      Assertions.assertThat(releasedFrame.getDispatchPostData().hasDispatcher()).isFalse();
      Assertions.assertThat(this.dispatchPostCache.findBySecondaryKey(cacheKey)).isEqualTo(releasedFrame);
    }

    // the dispatcher is not stored, therefore no row was written
    Assertions.assertThat(this.updateTimesById()).hasSize(5).isEqualTo(updateTimes);
  }

  @Test
  void unchangedDispatchPostsAreRequestedWithEtag() throws Exception {
    this.stubDispatchPosts(dispatchPostsResponse(true), "W/\"1\"");
    this.collect();
    var updateTimes = this.updateTimesById();

    this.simrailMock.stubFor(WireMock.get(WireMock.urlPathEqualTo("/stations-open"))
      .withHeader("If-None-Match", WireMock.equalTo("W/\"1\""))
      .willReturn(WireMock.aResponse().withStatus(304).withHeader("ETag", "W/\"1\"")));
    this.collect();

    this.simrailMock.verify(1, WireMock.getRequestedFor(WireMock.urlPathEqualTo("/stations-open"))
      .withHeader("If-None-Match", WireMock.equalTo("W/\"1\"")));
    Assertions.assertThat(this.updateTimesById()).hasSize(5).isEqualTo(updateTimes);
  }

  @Test
  void vanishedDispatchPostIsMarkedAsDeleted() throws Exception {
    this.stubDispatchPosts(dispatchPostsResponse(true), "W/\"1\"");
    this.collect();

    this.stubDispatchPosts(dispatchPostsResponse(true, BABY_ID), "W/\"2\"");
    this.collect();

    var deletedPostIds = this.dsl.select(Tables.DISPATCH_POST.FOREIGN_ID)
      .from(Tables.DISPATCH_POST)
      .where(Tables.DISPATCH_POST.DELETED.isTrue())
      .fetch(Tables.DISPATCH_POST.FOREIGN_ID);
    Assertions.assertThat(deletedPostIds).containsExactly(BABY_ID);
  }

  @Test
  void returningDispatchPostIsRestored() throws Exception {
    this.stubDispatchPosts(dispatchPostsResponse(true, BABY_ID), "W/\"1\"");
    this.collect();
    this.stubDispatchPosts(dispatchPostsResponse(true), "W/\"2\"");
    this.collect();
    this.stubDispatchPosts(dispatchPostsResponse(true, BABY_ID), "W/\"3\"");
    this.collect();

    this.stubDispatchPosts(dispatchPostsResponse(true), "W/\"4\"");
    this.collect();

    Assertions.assertThat(this.dsl.fetchCount(Tables.DISPATCH_POST, Tables.DISPATCH_POST.DELETED.isTrue())).isZero();
    Assertions.assertThat(this.dsl.fetchCount(Tables.DISPATCH_POST)).isEqualTo(5);
  }
}
