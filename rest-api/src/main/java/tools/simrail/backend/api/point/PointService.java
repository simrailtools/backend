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

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import tools.simrail.backend.api.configuration.CacheNames;
import tools.simrail.backend.api.generated.openapi.model.Point;
import tools.simrail.backend.api.generated.openapi.model.PointPage;
import tools.simrail.backend.api.pagination.IdCursor;
import tools.simrail.backend.api.pagination.KeysetPage;
import tools.simrail.backend.common.point.PointSearch;
import tools.simrail.backend.common.point.SimRailPoint;
import tools.simrail.backend.common.util.GeoUtil;

/**
 * Lists, finds and searches points.
 */
@Service
class PointService {

  private final PointSearch pointSearch;
  private final PointCatalog pointCatalog;

  @Autowired
  PointService(@NonNull PointSearch pointSearch, @NonNull PointCatalog pointCatalog) {
    this.pointSearch = pointSearch;
    this.pointCatalog = pointCatalog;
  }

  /**
   * Creates a filter that accepts points in one of the given countries.
   *
   * @param countries the countries to accept, null or empty to accept all countries.
   * @return a filter that accepts points in one of the given countries.
   */
  private static @NonNull Predicate<Point> isInCountries(@Nullable Collection<String> countries) {
    return point -> countries == null || countries.isEmpty() || countries.contains(point.country());
  }

  /**
   * Get the distance of the given point to the given position.
   *
   * @param point     the point to get the distance of.
   * @param latitude  the latitude of the position.
   * @param longitude the longitude of the position.
   * @return the distance of the given point to the given position in meters.
   */
  private static double distanceInMeters(@NonNull Point point, double latitude, double longitude) {
    var position = point.position();
    return GeoUtil.calculateHaversineDistance(latitude, longitude, position.latitude(), position.longitude());
  }

  /**
   * Get the entity tag of all points.
   *
   * @return the entity tag of all points.
   */
  public @NonNull String etag() {
    return this.pointCatalog.etag();
  }

  /**
   * Finds the point with the given id.
   *
   * @param id the id of the point.
   * @return the point with the given id, empty if no such point exists.
   */
  public @NonNull Optional<Point> findById(@NonNull UUID id) {
    return this.pointCatalog.findById(id);
  }

  /**
   * Finds the points with the given ids, unknown ids are ignored.
   *
   * @param ids the ids of the points.
   * @return the points with the given ids that exist.
   */
  public @NonNull List<Point> findByIds(@NonNull Collection<UUID> ids) {
    return ids.stream().map(this.pointCatalog::findById).flatMap(Optional::stream).toList();
  }

  /**
   * Lists a page of the points in the given countries, ordered by their id.
   *
   * @param countries the countries of the points, null or empty for all countries.
   * @param cursor    the cursor of the page to return, null for the first page.
   * @param limit     the maximum number of points on the page.
   * @return the requested page of points.
   */
  public @NonNull PointPage listPoints(@Nullable Collection<String> countries, @Nullable String cursor, int limit) {
    var afterId = IdCursor.decode(cursor);
    var points = this.pointCatalog.points().stream()
      .filter(point -> afterId == null || point.id().compareTo(afterId) > 0)
      .filter(isInCountries(countries))
      .limit(KeysetPage.fetchSize(limit))
      .toList();
    var page = KeysetPage.of(points, limit, point -> IdCursor.encode(point.id()));
    return new PointPage(page.items(), page.nextCursor());
  }

  /**
   * Searches the points whose name matches the given query, the best match first.
   *
   * @param query     the search query.
   * @param countries the countries of the points, null or empty for all countries.
   * @param limit     the maximum number of points to return.
   * @return the points matching the given query, the best match first.
   */
  @Cacheable(
    sync = true,
    cacheNames = CacheNames.POINT_SEARCH,
    key = "{'by_name', #query, #countries, #limit}")
  public @NonNull List<Point> searchByName(@NonNull String query, @Nullable Collection<String> countries, int limit) {
    return this.pointSearch.search(query, countries, limit).stream()
      .map(SimRailPoint::id)
      .map(this.pointCatalog::findById)
      .flatMap(Optional::stream)
      .toList();
  }

  /**
   * Finds the points within the given radius around the given position, the nearest point first.
   *
   * @param latitude       the latitude of the position.
   * @param longitude      the longitude of the position.
   * @param radiusInMeters the radius around the position in meters.
   * @param countries      the countries of the points, null or empty for all countries.
   * @param limit          the maximum number of points to return.
   * @return the points within the given radius around the given position, the nearest point first.
   */
  @Cacheable(
    sync = true,
    cacheNames = CacheNames.POINT_SEARCH,
    key = "{'by_position', #latitude, #longitude, #radiusInMeters, #countries, #limit}")
  public @NonNull List<Point> findNearby(
    double latitude,
    double longitude,
    int radiusInMeters,
    @Nullable Collection<String> countries,
    int limit
  ) {
    Comparator<Point> byDistance = Comparator.comparingDouble(point -> distanceInMeters(point, latitude, longitude));
    return this.pointCatalog.points().stream()
      .filter(isInCountries(countries))
      .filter(point -> distanceInMeters(point, latitude, longitude) <= radiusInMeters)
      .sorted(byDistance)
      .limit(limit)
      .toList();
  }
}
