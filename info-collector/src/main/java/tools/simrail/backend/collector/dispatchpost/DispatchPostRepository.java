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

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.common.point.SimRailPointProvider;
import tools.simrail.backend.common.util.MongoIdDecodeUtil;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.records.DispatchPostRecord;
import tools.simrail.backend.external.srpanel.model.SimRailPanelDispatchPost;

/**
 * Stores the collected dispatch posts in the database.
 */
@Repository
class DispatchPostRepository {

  // the api returns wrong positions for these dispatch posts
  private static final Map<String, Position> OVERRIDDEN_POSITIONS_BY_FOREIGN_ID = Map.of(
    "675330d44337b38ac4027545", new Position(50.354694, 20.011680), // Miechów
    "697a10a29fe8a2df5057fa25", new Position(51.669084, 19.780980), // Rokiciny
    "6978e5ce5a2d792511278eeb", new Position(51.538282, 19.717187) // Baby
  );

  private final DSLContext dsl;
  private final SimRailPointProvider pointProvider;

  @Autowired
  DispatchPostRepository(@NonNull DSLContext dsl, @NonNull SimRailPointProvider pointProvider) {
    this.dsl = dsl;
    this.pointProvider = pointProvider;
  }

  /**
   * Inserts the given dispatch posts or updates the stored dispatch posts. A stored dispatch post is only updated if
   * one of its stored columns actually changed, unchanged posts are not written. Posts that are located at an unknown
   * point are skipped.
   *
   * @param serverId      the id of the server on which the dispatch posts are located.
   * @param dispatchPosts the dispatch posts returned by the api, mapped by the id of the dispatch post.
   */
  public void saveDispatchPosts(@NonNull UUID serverId, @NonNull Map<UUID, SimRailPanelDispatchPost> dispatchPosts) {
    var now = Instant.now();
    var records = dispatchPosts.entrySet().stream()
      .map(entry -> this.mapDispatchPost(entry.getKey(), serverId, entry.getValue(), now))
      .filter(Objects::nonNull)
      .toList();
    if (!records.isEmpty()) {
      this.upsertDispatchPosts(records);
    }
  }

  /**
   * Marks all dispatch posts of the given server whose SimRail id is not contained in the given set as deleted.
   *
   * @param serverId       the id of the server to mark the removed dispatch posts on.
   * @param foreignPostIds the SimRail ids of the dispatch posts that still exist, must not be empty.
   */
  public void markUncontainedDispatchPostsAsDeleted(@NonNull UUID serverId, @NonNull Set<String> foreignPostIds) {
    var dispatchPost = Tables.DISPATCH_POST;
    this.dsl.update(dispatchPost)
      .set(dispatchPost.DELETED, true)
      .set(dispatchPost.UPDATED_AT, Instant.now())
      .where(dispatchPost.SERVER_ID.eq(serverId))
      .and(dispatchPost.DELETED.isFalse())
      .and(dispatchPost.FOREIGN_ID.notIn(foreignPostIds))
      .execute();
  }

  /**
   * Inserts or updates the given dispatch post records in a single statement.
   *
   * @param records the records to insert or update.
   */
  private void upsertDispatchPosts(@NonNull Collection<DispatchPostRecord> records) {
    var dispatchPost = Tables.DISPATCH_POST;
    var storedColumns = DSL.row(
      dispatchPost.POINT_ID,
      dispatchPost.NAME,
      dispatchPost.DIFFICULTY_LEVEL,
      dispatchPost.POS_LATITUDE,
      dispatchPost.POS_LONGITUDE,
      dispatchPost.IMAGE_URLS,
      dispatchPost.DELETED);
    var newColumns = DSL.row(
      DSL.excluded(dispatchPost.POINT_ID),
      DSL.excluded(dispatchPost.NAME),
      DSL.excluded(dispatchPost.DIFFICULTY_LEVEL),
      DSL.excluded(dispatchPost.POS_LATITUDE),
      DSL.excluded(dispatchPost.POS_LONGITUDE),
      DSL.excluded(dispatchPost.IMAGE_URLS),
      DSL.excluded(dispatchPost.DELETED));
    this.dsl.insertInto(dispatchPost, dispatchPost.fields())
      .valuesOfRecords(records)
      .onConflict(dispatchPost.ID)
      .doUpdate()
      .set(dispatchPost.POINT_ID, DSL.excluded(dispatchPost.POINT_ID))
      .set(dispatchPost.NAME, DSL.excluded(dispatchPost.NAME))
      .set(dispatchPost.DIFFICULTY_LEVEL, DSL.excluded(dispatchPost.DIFFICULTY_LEVEL))
      .set(dispatchPost.POS_LATITUDE, DSL.excluded(dispatchPost.POS_LATITUDE))
      .set(dispatchPost.POS_LONGITUDE, DSL.excluded(dispatchPost.POS_LONGITUDE))
      .set(dispatchPost.IMAGE_URLS, DSL.excluded(dispatchPost.IMAGE_URLS))
      .set(dispatchPost.DELETED, DSL.excluded(dispatchPost.DELETED))
      .set(dispatchPost.UPDATED_AT, DSL.excluded(dispatchPost.UPDATED_AT))
      .where(storedColumns.isDistinctFrom(newColumns))
      .execute();
  }

  /**
   * Creates the database record of the given dispatch post.
   *
   * @param id           the id of the dispatch post.
   * @param serverId     the id of the server on which the dispatch post is located.
   * @param dispatchPost the dispatch post returned by the api.
   * @param now          the current time, used as the update time of the record.
   * @return the database record of the dispatch post, null if the post is located at an unknown point.
   */
  private @Nullable DispatchPostRecord mapDispatchPost(
    @NonNull UUID id,
    @NonNull UUID serverId,
    @NonNull SimRailPanelDispatchPost dispatchPost,
    @NonNull Instant now
  ) {
    var point = this.pointProvider.findPointByName(dispatchPost.stationName()).orElse(null);
    if (point == null) {
      return null;
    }

    var registeredAt = MongoIdDecodeUtil.parseMongoId(dispatchPost.id());
    var position = OVERRIDDEN_POSITIONS_BY_FOREIGN_ID.getOrDefault(
      dispatchPost.id(),
      new Position(dispatchPost.positionLatitude(), dispatchPost.positionLongitude()));
    var imageUrls = Stream.of(dispatchPost.image1Url(), dispatchPost.image2Url(), dispatchPost.image3Url())
      .filter(Objects::nonNull)
      .distinct()
      .toList();
    return new DispatchPostRecord(
      id,
      serverId,
      dispatchPost.id(),
      point.id(),
      dispatchPost.stationName(),
      dispatchPost.difficulty(),
      position.latitude(),
      position.longitude(),
      imageUrls,
      false,
      registeredAt,
      now);
  }

  /**
   * A geo position.
   *
   * @param latitude  the latitude of the position.
   * @param longitude the longitude of the position.
   */
  private record Position(double latitude, double longitude) {

  }
}
