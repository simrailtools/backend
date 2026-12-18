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

import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import tools.simrail.backend.api.error.ResourceNotFoundException;
import tools.simrail.backend.api.generated.openapi.api.DispatchPostsV3Api;
import tools.simrail.backend.api.generated.openapi.model.DispatchPost;
import tools.simrail.backend.api.generated.openapi.model.DispatchPostPage;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;

/**
 * Implementation of the dispatch post routes.
 */
@RestController
final class DispatchPostV3Controller implements DispatchPostsV3Api {

  private final DispatchPostService dispatchPostService;

  @Autowired
  DispatchPostV3Controller(@NonNull DispatchPostService dispatchPostService) {
    this.dispatchPostService = dispatchPostService;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<DispatchPostPage> listDispatchPosts(
    @Nullable UUID serverId,
    @Nullable UUID pointId,
    @Nullable Integer difficulty,
    @Nullable Boolean deleted,
    @Nullable String cursor,
    @NonNull Integer limit
  ) {
    var filter = new DispatchPostFilter(serverId, pointId, difficulty, deleted);
    return ResponseEntity.ok(this.dispatchPostService.listDispatchPosts(filter, cursor, limit));
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<DispatchPost> getDispatchPost(@NonNull UUID id) {
    return this.dispatchPostService.findById(id)
      .map(ResponseEntity::ok)
      .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.DISPATCH_POST_NOT_FOUND, "Dispatch post", id));
  }
}
