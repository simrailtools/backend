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

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.simrail.backend.api.configuration.CacheNames;
import tools.simrail.backend.api.generated.openapi.model.GeoPosition;
import tools.simrail.backend.external.brouter.BRouterApiClient;
import tools.simrail.backend.external.brouter.request.BRouterRouteRequest;

/**
 * Resolves the polyline along a list of waypoints using the rail profile of BRouter.
 */
@Component
public class RoutePolylineResolver {

  private static final Logger LOGGER = LoggerFactory.getLogger(RoutePolylineResolver.class);

  private final JsonMapper jsonMapper;
  private final BRouterApiClient bRouterApiClient;

  @Autowired
  RoutePolylineResolver(@NonNull JsonMapper jsonMapper, @NonNull BRouterApiClient bRouterApiClient) {
    this.jsonMapper = jsonMapper;
    this.bRouterApiClient = bRouterApiClient;
  }

  /**
   * Converts the given GeoJSON coordinates (each an array of longitude and latitude) into positions.
   *
   * @param coordinates the GeoJSON coordinates to convert.
   * @return the positions of the given coordinates.
   */
  private static @NonNull List<GeoPosition> toPositions(@NonNull JsonNode coordinates) {
    var positions = new ArrayList<GeoPosition>(coordinates.size());
    for (var index = 0; index < coordinates.size(); index++) {
      var coordinate = coordinates.get(index);
      positions.add(new GeoPosition(coordinate.path(1).asDouble(), coordinate.path(0).asDouble()));
    }

    return positions;
  }

  /**
   * Resolves the polyline along the given waypoints. Polylines are cached for a long time as the rail network does not
   * change, failed lookups are not cached.
   *
   * @param waypoints the waypoints that the polyline must pass, in order.
   * @return the positions along the polyline.
   * @throws RoutePolylineUnavailableException if no polyline could be resolved along the given waypoints.
   */
  @Cacheable(cacheNames = CacheNames.ROUTE_POLYLINES, sync = true)
  public @NonNull List<GeoPosition> resolvePolyline(@NonNull List<GeoPosition> waypoints) {
    if (waypoints.size() < 2) {
      throw new RoutePolylineUnavailableException("At least two waypoints are required", null);
    }

    var positions = waypoints.stream()
      .map(waypoint -> new BRouterRouteRequest.GeoPosition(waypoint.latitude(), waypoint.longitude()))
      .toList();
    var request = new BRouterRouteRequest(
      positions,
      "rail",
      BRouterRouteRequest.AlternativeMode.DEFAULT,
      BRouterRouteRequest.OutputFormat.GEOJSON);

    try {
      var routeGeoJson = this.jsonMapper.readTree(this.bRouterApiClient.route(request));
      var coordinates = routeGeoJson.path("features").path(0).path("geometry").path("coordinates");
      return toPositions(coordinates);
    } catch (RestClientException | JacksonException exception) {
      LOGGER.debug("Unable to resolve polyline from BRouter", exception);
      throw new RoutePolylineUnavailableException("Unable to resolve polyline from BRouter", exception);
    }
  }
}
