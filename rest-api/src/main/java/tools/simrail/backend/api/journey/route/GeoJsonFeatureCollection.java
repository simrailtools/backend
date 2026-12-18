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

package tools.simrail.backend.api.journey.route;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.NonNull;
import tools.simrail.backend.api.generated.openapi.model.GeoPosition;

/**
 * A GeoJSON feature collection (RFC 7946) describing the route of a journey: one point feature per stop along the route
 * and a line string feature with the polyline of the route.
 *
 * @param type     the GeoJSON type, always {@code FeatureCollection}.
 * @param metadata additional information about the route (foreign member, RFC 7946 section 6.1).
 * @param features the features of the route.
 */
public record GeoJsonFeatureCollection(
  @NonNull String type,
  @NonNull Metadata metadata,
  @NonNull List<Feature> features
) {

  /**
   * Builds the feature collection of the route of a journey.
   *
   * @param journeyId the id of the journey.
   * @param stops     the stops along the route, in the order they are visited.
   * @param polyline  the polyline of the route.
   * @return the feature collection of the route of the journey.
   */
  public static @NonNull GeoJsonFeatureCollection ofRoute(
    @NonNull UUID journeyId,
    @NonNull List<RouteStop> stops,
    @NonNull List<GeoPosition> polyline
  ) {
    var stopFeatures = stops.stream().map(Feature::ofStop);
    var lineFeature = Feature.ofPolyline(polyline);
    var features = Stream.concat(stopFeatures, Stream.of(lineFeature)).toList();
    return new GeoJsonFeatureCollection("FeatureCollection", new Metadata(journeyId), features);
  }

  /**
   * Converts the given position into GeoJSON coordinates (longitude first).
   *
   * @param position the position to convert.
   * @return the GeoJSON coordinates of the given position.
   */
  private static @NonNull List<Double> toCoordinates(@NonNull GeoPosition position) {
    return List.of(position.longitude(), position.latitude());
  }

  /**
   * Additional information about the route.
   *
   * @param journeyId the id of the journey that the route belongs to.
   */
  public record Metadata(@NonNull UUID journeyId) {

  }

  /**
   * A single GeoJSON feature.
   *
   * @param type       the GeoJSON type, always {@code Feature}.
   * @param geometry   the geometry of the feature.
   * @param properties the properties of the feature, empty if the feature has no properties.
   */
  public record Feature(@NonNull String type, @NonNull Geometry geometry, @NonNull Map<String, Object> properties) {

    /**
     * Builds a point feature for the given stop.
     *
     * @param stop the stop to build the feature for.
     * @return a point feature for the given stop.
     */
    static @NonNull Feature ofStop(@NonNull RouteStop stop) {
      var geometry = new Geometry("Point", toCoordinates(stop.position()));
      var properties = Map.<String, Object>of(
        "id", stop.pointId(),
        "name", stop.name(),
        "stopPlace", stop.stopPlace(),
        "inPlayableBorder", stop.playable());
      return new Feature("Feature", geometry, properties);
    }

    /**
     * Builds a line string feature for the given polyline.
     *
     * @param polyline the positions along the polyline.
     * @return a line string feature for the given polyline.
     */
    static @NonNull Feature ofPolyline(@NonNull List<GeoPosition> polyline) {
      var coordinates = polyline.stream().map(GeoJsonFeatureCollection::toCoordinates).toList();
      return new Feature("Feature", new Geometry("LineString", coordinates), Map.of());
    }
  }

  /**
   * The geometry of a GeoJSON feature.
   *
   * @param type        the GeoJSON geometry type, for example {@code Point} or {@code LineString}.
   * @param coordinates the coordinates of the geometry, their structure depends on the type of the geometry.
   */
  public record Geometry(@NonNull String type, @NonNull List<?> coordinates) {

  }
}
