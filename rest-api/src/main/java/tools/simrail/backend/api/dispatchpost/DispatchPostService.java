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

import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import tools.simrail.backend.api.generated.openapi.model.DispatchPost;
import tools.simrail.backend.api.generated.openapi.model.DispatchPostPage;
import tools.simrail.backend.api.pagination.IdCursor;
import tools.simrail.backend.api.pagination.KeysetPage;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.proto.EventBusProto;
import tools.simrail.backend.database.generated.jooq.tables.records.DispatchPostRecord;

/**
 * Provides the dispatch posts combined with their current dispatcher.
 */
@Service
final class DispatchPostService {

  private final DispatchPostApiMapper dispatchPostMapper;
  private final DispatchPostRepository dispatchPostRepository;
  private final DataCache<EventBusProto.DispatchPostUpdateFrame> dispatchPostDataCache;

  @Autowired
  DispatchPostService(
    @NonNull DispatchPostApiMapper dispatchPostMapper,
    @NonNull DispatchPostRepository dispatchPostRepository,
    @NonNull @Qualifier("dispatch_post_cache") DataCache<EventBusProto.DispatchPostUpdateFrame> dispatchPostDataCache
  ) {
    this.dispatchPostMapper = dispatchPostMapper;
    this.dispatchPostRepository = dispatchPostRepository;
    this.dispatchPostDataCache = dispatchPostDataCache;
  }

  /**
   * Finds the dispatch post with the given id.
   *
   * @param id the id of the dispatch post.
   * @return the dispatch post with the given id, empty if no such dispatch post exists.
   */
  public @NonNull Optional<DispatchPost> findById(@NonNull UUID id) {
    return this.dispatchPostRepository.findById(id).map(this::toDispatchPost);
  }

  /**
   * Lists a page of the dispatch posts matching the given filter, ordered by their id.
   *
   * @param filter the filter that the dispatch posts must match.
   * @param cursor the cursor of the page to return, null for the first page.
   * @param limit  the maximum number of dispatch posts on the page.
   * @return the requested page of dispatch posts.
   */
  public @NonNull DispatchPostPage listDispatchPosts(
    @NonNull DispatchPostFilter filter,
    @Nullable String cursor,
    int limit
  ) {
    var afterId = IdCursor.decode(cursor);
    var posts = this.dispatchPostRepository.findMatching(filter, afterId, KeysetPage.fetchSize(limit));
    var page = KeysetPage.of(posts, limit, post -> IdCursor.encode(post.getId())).map(this::toDispatchPost);
    return new DispatchPostPage(page.items(), page.nextCursor());
  }

  private @NonNull DispatchPost toDispatchPost(@NonNull DispatchPostRecord post) {
    var dispatcher = this.findDispatcher(post.getId());
    return this.dispatchPostMapper.toDispatchPost(post, dispatcher);
  }

  /**
   * Finds the user that is currently dispatching at the post with the given id.
   *
   * @param postId the id of the dispatch post.
   * @return the current dispatcher of the post, null if the post is not occupied.
   */
  private EventBusProto.@Nullable User findDispatcher(@NonNull UUID postId) {
    var updateFrame = this.dispatchPostDataCache.findByPrimaryKey(postId.toString());
    if (updateFrame == null || !updateFrame.getDispatchPostData().hasDispatcher()) {
      return null;
    }

    return updateFrame.getDispatchPostData().getDispatcher();
  }
}
