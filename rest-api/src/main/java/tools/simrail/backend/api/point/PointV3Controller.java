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
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import tools.simrail.backend.api.error.ResourceNotFoundException;
import tools.simrail.backend.api.generated.openapi.api.PointsV3Api;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;
import tools.simrail.backend.api.generated.openapi.model.IdBatchRequest;
import tools.simrail.backend.api.generated.openapi.model.Point;
import tools.simrail.backend.api.generated.openapi.model.PointPage;

/**
 * Implementation of the point routes.
 */
@RestController
final class PointV3Controller implements PointsV3Api {

  private final PointService pointService;

  @Autowired
  PointV3Controller(@NonNull PointService pointService) {
    this.pointService = pointService;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<PointPage> listPoints(
    @Nullable Set<String> countries,
    @Nullable String cursor,
    @NonNull Integer limit,
    @Nullable String ifNoneMatch
  ) {
    var page = this.pointService.listPoints(countries, cursor, limit);
    return ResponseEntity.ok().eTag(this.pointService.etag()).body(page);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<Point> getPoint(@NonNull UUID id, @Nullable String ifNoneMatch) {
    return this.pointService.findById(id)
      .map(point -> ResponseEntity.ok().eTag(this.pointService.etag()).body(point))
      .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.POINT_NOT_FOUND, "Point", id));
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<List<Point>> getPoints(@NonNull IdBatchRequest idBatchRequest) {
    return ResponseEntity.ok(this.pointService.findByIds(idBatchRequest.ids()));
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<List<Point>> searchPoints(
    @NonNull String query,
    @Nullable Set<String> countries,
    @NonNull Integer limit
  ) {
    return ResponseEntity.ok(this.pointService.searchByName(query, countries, limit));
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<List<Point>> listNearbyPoints(
    @NonNull Double lat,
    @NonNull Double lon,
    @NonNull Integer radius,
    @Nullable Set<String> countries,
    @NonNull Integer limit
  ) {
    return ResponseEntity.ok(this.pointService.findNearby(lat, lon, radius, countries, limit));
  }
}
