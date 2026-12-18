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

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import tools.simrail.backend.api.generated.openapi.model.Point;
import tools.simrail.backend.api.generated.openapi.model.PointPlatform;
import tools.simrail.backend.api.shared.ContentETag;
import tools.simrail.backend.common.point.SimRailPoint;
import tools.simrail.backend.common.point.SimRailPointProvider;
import tools.simrail.backend.common.signal.PlatformSignalProvider;

/**
 * All points as api models. The points are static data that only changes with a new release, so they are mapped once on
 * startup and share a single entity tag.
 */
@Component
final class PointCatalog {

  private static final Comparator<Point> BY_ID = Comparator.comparing(Point::id);
  private static final Comparator<PointPlatform> PLATFORM_ORDER =
    Comparator.comparing(PointPlatform::track).thenComparing(PointPlatform::platform);

  private final String etag;
  private final List<Point> points;
  private final Map<UUID, Point> pointsById;

  @Autowired
  PointCatalog(
    @NonNull JsonMapper jsonMapper,
    @NonNull PointApiMapper pointMapper,
    @NonNull SimRailPointProvider pointProvider,
    @NonNull PlatformSignalProvider platformSignalProvider
  ) {
    this.points = pointProvider.getPoints().stream()
      .map(point -> pointMapper.toPoint(point, platformsOf(point, pointMapper, platformSignalProvider)))
      .sorted(BY_ID)
      .toList();
    this.pointsById = this.points.stream().collect(Collectors.toUnmodifiableMap(Point::id, Function.identity()));
    this.etag = ContentETag.of(jsonMapper, this.points);
  }

  /**
   * Get the platforms of the given point, derived from the signals at the platforms of the point.
   *
   * @param point                  the point to get the platforms of.
   * @param pointMapper            the mapper to convert the signals into platforms.
   * @param platformSignalProvider the provider for the signals at the end of platforms.
   * @return the platforms of the given point, ordered by track and platform.
   */
  private static @NonNull List<PointPlatform> platformsOf(
    @NonNull SimRailPoint point,
    @NonNull PointApiMapper pointMapper,
    @NonNull PlatformSignalProvider platformSignalProvider
  ) {
    return platformSignalProvider.findSignalsByPoint(point.id()).stream()
      .map(pointMapper::toPlatform)
      .distinct()
      .sorted(PLATFORM_ORDER)
      .toList();
  }

  /**
   * Get the entity tag of the catalog, which changes whenever any point changes.
   *
   * @return the entity tag of the catalog.
   */
  public @NonNull String etag() {
    return this.etag;
  }

  /**
   * Get all points, ordered by their id.
   *
   * @return all points, ordered by their id.
   */
  public @NonNull List<Point> points() {
    return this.points;
  }

  /**
   * Finds the point with the given id.
   *
   * @param id the id of the point.
   * @return the point with the given id, empty if no such point exists.
   */
  public @NonNull Optional<Point> findById(@NonNull UUID id) {
    return Optional.ofNullable(this.pointsById.get(id));
  }
}
