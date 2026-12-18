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

package tools.simrail.backend.common.point;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.index.strtree.STRtree;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.simrail.backend.common.util.GeoUtil;

/**
 * Provides the points of the SimRail map, loaded from the bundled {@code data/points.json} file.
 */
@Service
public final class SimRailPointProvider {

  private final List<SimRailPoint> points;
  private final Map<UUID, SimRailPoint> pointsById;
  private final Map<String, SimRailPoint> pointsByName;
  private final LazyConstant<STRtree> boundingBoxIndex = LazyConstant.of(this::buildBoundingBoxIndex);

  @Autowired
  SimRailPointProvider(
    @NonNull JsonMapper jsonMapper,
    @NonNull @Value("classpath:data/points.json") Resource pointsResource
  ) throws IOException {
    var pointListType = jsonMapper.getTypeFactory().constructCollectionType(List.class, SimRailPoint.class);
    try (var inputStream = pointsResource.getInputStream()) {
      this.points = jsonMapper.readerFor(pointListType)
        .without(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
        .readValue(inputStream);
    }

    this.pointsById = this.points.stream().collect(Collectors.toMap(SimRailPoint::id, Function.identity()));
    this.pointsByName = this.points.stream()
      .flatMap(point -> point.pointNames().stream().map(name -> Map.entry(name, point)))
      .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
  }

  /**
   * Get all points that are known to this provider.
   *
   * @return all points that are known to this provider.
   */
  public @NonNull List<SimRailPoint> getPoints() {
    return this.points;
  }

  /**
   * Finds a single point based on the given internal point id.
   *
   * @param id the internal id of the point to get.
   * @return an optional holding the point if one with the given internal id exists.
   */
  public @NonNull Optional<SimRailPoint> findPointByIntId(@NonNull UUID id) {
    return Optional.ofNullable(this.pointsById.get(id));
  }

  /**
   * Finds a single point based on one of the SimRail names of the point.
   *
   * @param name the name of the point to get.
   * @return an optional holding the point if one with the given name exists.
   */
  public @NonNull Optional<SimRailPoint> findPointByName(@NonNull String name) {
    return Optional.ofNullable(this.pointsByName.get(name));
  }

  /**
   * Finds a single point whose bounding box contains the given geo coordinate. If the bounding boxes of multiple points
   * contain the coordinate, the point that comes first in the points file is returned.
   *
   * @param longitude the longitude that should be in the bounding box of the point.
   * @param latitude  the latitude that should be in the bounding box of the point.
   * @return an optional holding the point whose bounding box contains the given coordinate if one exists.
   */
  public @NonNull Optional<SimRailPoint> findPointWherePosInBounds(double longitude, double latitude) {
    var coordinate = new Coordinate(longitude, latitude);
    var geoPoint = GeoUtil.GEOMETRY_FACTORY.createPoint(coordinate);
    List<?> candidatePointIndexes = this.boundingBoxIndex.get().query(geoPoint.getEnvelopeInternal());
    return candidatePointIndexes.stream()
      .map(Integer.class::cast)
      .sorted(Comparator.naturalOrder())
      .map(this.points::get)
      .filter(point -> point.boundingBox().contains(geoPoint))
      .findFirst();
  }

  /**
   * Builds a spatial index over the bounding boxes of all points. The items in the index are the indexes of the points
   * in the point list, which allows to keep the order of the points file when multiple bounding boxes match.
   *
   * @return a spatial index over the bounding boxes of all points.
   */
  private @NonNull STRtree buildBoundingBoxIndex() {
    var index = new STRtree();
    for (var pointIndex = 0; pointIndex < this.points.size(); pointIndex++) {
      var boundingBox = this.points.get(pointIndex).boundingBox();
      index.insert(boundingBox.envelope(), pointIndex);
    }

    index.build();
    return index;
  }
}
