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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import tools.simrail.backend.api.configuration.CacheNames;
import tools.simrail.backend.api.error.ResourceNotFoundException;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;
import tools.simrail.backend.api.generated.openapi.model.GeoPosition;
import tools.simrail.backend.api.journey.JourneyPointMapper;
import tools.simrail.backend.api.journey.data.JourneyRepository;
import tools.simrail.backend.api.journey.domain.JourneyTimelineCalculator;
import tools.simrail.backend.api.journey.domain.JourneyTimelineEvent;
import tools.simrail.backend.api.shared.CommonApiMapper;
import tools.simrail.backend.common.journey.JourneyPlanEvent;

/**
 * Builds the route of journeys: the points along the route and the polyline connecting them.
 */
@Service
public class JourneyRouteService {

  private final CommonApiMapper commonApiMapper;
  private final JourneyPointMapper journeyPointMapper;
  private final JourneyRepository journeyRepository;
  private final RoutePolylineResolver polylineResolver;

  @Autowired
  JourneyRouteService(
    @NonNull CommonApiMapper commonApiMapper,
    @NonNull JourneyPointMapper journeyPointMapper,
    @NonNull JourneyRepository journeyRepository,
    @NonNull RoutePolylineResolver polylineResolver
  ) {
    this.commonApiMapper = commonApiMapper;
    this.journeyPointMapper = journeyPointMapper;
    this.journeyRepository = journeyRepository;
    this.polylineResolver = polylineResolver;
  }

  /**
   * Get the route of the journey with the given id. The polyline is resolved via BRouter along the stations of the
   * route; stop places are skipped as waypoints because BRouter routes through them anyway.
   *
   * @param journeyId         the id of the journey.
   * @param includeCancelled  if cancelled events should be part of the route.
   * @param includeAdditional if additional events should be part of the route.
   * @param allowFallback     if a straight line between the stops should be returned if no polyline is available.
   * @return the route of the journey with the given id as GeoJSON feature collection.
   * @throws ResourceNotFoundException if the journey does not exist or no route is available for it.
   */
  @Cacheable(cacheNames = CacheNames.JOURNEY_ROUTES, sync = true)
  public @NonNull GeoJsonFeatureCollection getRoute(
    @NonNull UUID journeyId,
    boolean includeCancelled,
    boolean includeAdditional,
    boolean allowFallback
  ) {
    var journey = this.journeyRepository.findDetailsById(journeyId)
      .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.JOURNEY_NOT_FOUND, "Journey", journeyId));
    var timeline = JourneyTimelineCalculator.calculate(journey.events(), journey.actuals(), journey.status());
    var firstEventByPoint = timeline.stream()
      .filter(event -> includeCancelled || !event.cancelled())
      .map(JourneyTimelineEvent::plan)
      .filter(plan -> includeAdditional || !plan.additional())
      .collect(Collectors.toMap(
        JourneyPlanEvent::pointId,
        Function.identity(),
        (first, _) -> first,
        LinkedHashMap::new));
    var stops = firstEventByPoint.values().stream().map(this::toRouteStop).toList();
    var waypoints = stops.stream().filter(stop -> !stop.stopPlace()).map(RouteStop::position).toList();

    List<GeoPosition> polyline;
    try {
      polyline = this.polylineResolver.resolvePolyline(waypoints);
    } catch (RoutePolylineUnavailableException _) {
      if (!allowFallback) {
        throw new ResourceNotFoundException(ErrorCode.ROUTE_NOT_FOUND, "Route of journey", journeyId);
      }
      polyline = stops.stream().map(RouteStop::position).toList();
    }

    return GeoJsonFeatureCollection.ofRoute(journeyId, stops, polyline);
  }

  /**
   * Builds the route stop at the point of the given event.
   *
   * @param event the event to build the route stop for.
   * @return the route stop at the point of the given event.
   */
  private @NonNull RouteStop toRouteStop(@NonNull JourneyPlanEvent event) {
    var point = this.journeyPointMapper.requirePoint(event.pointId());
    var position = this.commonApiMapper.toGeoPosition(point.position());
    return new RouteStop(point.id(), point.name(), position, point.stopPlace(), event.inPlayableBorder());
  }
}
