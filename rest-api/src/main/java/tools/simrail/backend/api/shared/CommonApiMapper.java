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

package tools.simrail.backend.api.shared;

import java.net.URI;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ValueMapping;
import tools.simrail.backend.api.generated.openapi.model.GeoPosition;
import tools.simrail.backend.api.generated.openapi.model.User;
import tools.simrail.backend.api.generated.openapi.model.UserPlatform;
import tools.simrail.backend.common.point.SimRailPointPosition;
import tools.simrail.backend.common.proto.EventBusProto;

/**
 * Mappings to api models that are shared between the resources, used by other mappers via {@code uses}.
 */
@Mapper
public interface CommonApiMapper {

  /**
   * Maps the given position of a point to a geo position.
   */
  default @NonNull GeoPosition toGeoPosition(@NonNull SimRailPointPosition position) {
    return this.toGeoPosition(position.latitude(), position.longitude());
  }

  /**
   * Maps the given position from the event bus to a geo position.
   */
  default @NonNull GeoPosition toGeoPosition(EventBusProto.@NonNull GeoPosition position) {
    return this.toGeoPosition(position.getLatitude(), position.getLongitude());
  }

  /**
   * Creates a geo position from the given coordinates.
   */
  default @NonNull GeoPosition toGeoPosition(double latitude, double longitude) {
    return new GeoPosition(latitude, longitude);
  }

  /**
   * Maps the given user from the event bus to a user reference, null if no user is given.
   */
  default @Nullable User toUser(EventBusProto.@Nullable User user) {
    return user == null ? null : new User(user.getId(), this.toUserPlatform(user.getPlatform()));
  }

  /**
   * Maps the given platform from the event bus to the platform of the api.
   */
  @ValueMapping(source = MappingConstants.ANY_REMAINING, target = MappingConstants.THROW_EXCEPTION)
  @NonNull UserPlatform toUserPlatform(EventBusProto.@NonNull UserPlatform platform);

  /**
   * Parses the given string into a uri.
   */
  default @NonNull URI toUri(@NonNull String uri) {
    return URI.create(uri);
  }
}
