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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import tools.simrail.backend.api.generated.openapi.model.DispatchPost;
import tools.simrail.backend.api.generated.openapi.model.GeoPosition;
import tools.simrail.backend.api.shared.CommonApiMapper;
import tools.simrail.backend.common.proto.EventBusProto;
import tools.simrail.backend.database.generated.jooq.tables.records.DispatchPostRecord;

/**
 * Maps dispatch posts to the api model.
 */
@Mapper(uses = CommonApiMapper.class)
interface DispatchPostApiMapper {

  /**
   * Maps the given dispatch post to the api model.
   *
   * @param post       the dispatch post to map.
   * @param dispatcher the user that is currently dispatching at the post, null if the post is not occupied.
   * @return the api model of the given dispatch post.
   */
  @Mapping(target = "id", source = "post.id")
  @Mapping(target = "position", source = "post")
  @Mapping(target = "dispatcher", source = "dispatcher")
  @Mapping(target = "lastUpdatedTime", source = "post.updatedAt")
  @Mapping(target = "difficulty", source = "post.difficultyLevel")
  @Mapping(target = "registeredTime", source = "post.registeredSince")
  @NonNull DispatchPost toDispatchPost(@NonNull DispatchPostRecord post, EventBusProto.@Nullable User dispatcher);

  /**
   * Get the position of the given dispatch post.
   *
   * @param post the dispatch post to get the position of.
   * @return the position of the given dispatch post.
   */
  default @NonNull GeoPosition toPosition(@NonNull DispatchPostRecord post) {
    return new GeoPosition(post.getPosLatitude(), post.getPosLongitude());
  }
}
