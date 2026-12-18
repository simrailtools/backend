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

package tools.simrail.backend.api.point;

import java.util.List;
import org.jspecify.annotations.NonNull;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import tools.simrail.backend.api.generated.openapi.model.Point;
import tools.simrail.backend.api.generated.openapi.model.PointPlatform;
import tools.simrail.backend.api.shared.CommonApiMapper;
import tools.simrail.backend.common.point.SimRailPoint;
import tools.simrail.backend.common.signal.PlatformSignal;

/**
 * Maps points to the api model.
 */
@Mapper(uses = CommonApiMapper.class)
interface PointApiMapper {

  /**
   * Maps the given point to the api model.
   */
  @Mapping(target = "platforms", source = "platforms")
  @NonNull Point toPoint(@NonNull SimRailPoint point, @NonNull List<PointPlatform> platforms);

  /**
   * Maps the given signal at a platform to the platform it is located at.
   */
  @NonNull PointPlatform toPlatform(@NonNull PlatformSignal signal);
}
