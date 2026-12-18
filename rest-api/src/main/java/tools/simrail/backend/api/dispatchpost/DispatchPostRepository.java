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

package tools.simrail.backend.api.dispatchpost;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.records.DispatchPostRecord;

/**
 * Read access to the dispatch posts stored in the database.
 */
@Repository
class DispatchPostRepository {

  private final DSLContext dsl;

  @Autowired
  DispatchPostRepository(@NonNull DSLContext dsl) {
    this.dsl = dsl;
  }

  /**
   * Builds the condition that a dispatch post must match for the given filter.
   *
   * @param filter the filter to build the condition for.
   * @return the condition for the given filter, a no-op condition if all dispatch posts match.
   */
  private static @NonNull Condition conditionOf(@NonNull DispatchPostFilter filter) {
    var dispatchPost = Tables.DISPATCH_POST;
    var pointCondition = filter.pointId() == null ? DSL.noCondition() : dispatchPost.POINT_ID.eq(filter.pointId());
    var deletedCondition = filter.deleted() == null ? DSL.noCondition() : dispatchPost.DELETED.eq(filter.deleted());
    var serverCondition = filter.serverId() == null ? DSL.noCondition() : dispatchPost.SERVER_ID.eq(filter.serverId());
    var difficultyCondition = filter.difficulty() == null
      ? DSL.noCondition()
      : dispatchPost.DIFFICULTY_LEVEL.eq(filter.difficulty());
    return DSL.and(pointCondition, deletedCondition, serverCondition, difficultyCondition);
  }

  /**
   * Finds the dispatch post with the given id.
   *
   * @param id the id of the dispatch post.
   * @return the dispatch post with the given id, empty if no such dispatch post exists.
   */
  public @NonNull Optional<DispatchPostRecord> findById(@NonNull UUID id) {
    return this.dsl.selectFrom(Tables.DISPATCH_POST).where(Tables.DISPATCH_POST.ID.eq(id)).fetchOptional();
  }

  /**
   * Finds the dispatch posts matching the given filter, ordered by their id.
   *
   * @param filter  the filter that the dispatch posts must match.
   * @param afterId the id after which the dispatch posts start, null to start with the first dispatch post.
   * @param limit   the maximum number of dispatch posts to return.
   * @return the dispatch posts matching the given filter, ordered by their id.
   */
  public @NonNull List<DispatchPostRecord> findMatching(
    @NonNull DispatchPostFilter filter,
    @Nullable UUID afterId,
    int limit
  ) {
    var keysetCondition = afterId == null ? DSL.noCondition() : Tables.DISPATCH_POST.ID.gt(afterId);
    return this.dsl.selectFrom(Tables.DISPATCH_POST)
      .where(conditionOf(filter))
      .and(keysetCondition)
      .orderBy(Tables.DISPATCH_POST.ID)
      .limit(limit)
      .fetch();
  }
}
