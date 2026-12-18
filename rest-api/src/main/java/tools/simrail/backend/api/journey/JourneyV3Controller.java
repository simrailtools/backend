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

package tools.simrail.backend.api.journey;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import tools.simrail.backend.api.generated.openapi.api.JourneysV3Api;
import tools.simrail.backend.api.generated.openapi.model.ActiveJourney;
import tools.simrail.backend.api.generated.openapi.model.Journey;
import tools.simrail.backend.api.generated.openapi.model.JourneyBatchRequest;
import tools.simrail.backend.api.generated.openapi.model.JourneyPlayableEntryPage;
import tools.simrail.backend.api.generated.openapi.model.JourneySummaryPage;
import tools.simrail.backend.api.generated.openapi.model.JourneyTransportType;
import tools.simrail.backend.api.generated.openapi.model.VehicleSequence;
import tools.simrail.backend.api.journey.route.GeoJsonFeatureCollection;
import tools.simrail.backend.api.journey.route.JourneyRouteService;
import tools.simrail.backend.api.journey.vehicle.VehicleSequenceService;

/**
 * Implements the journey routes of the api.
 */
@RestController
class JourneyV3Controller implements JourneysV3Api {

  private final JourneyService journeyService;
  private final JourneyRouteService routeService;
  private final JourneySearchService searchService;
  private final VehicleSequenceService vehicleSequenceService;

  @Autowired
  JourneyV3Controller(
    @NonNull JourneyService journeyService,
    @NonNull JourneyRouteService routeService,
    @NonNull JourneySearchService searchService,
    @NonNull VehicleSequenceService vehicleSequenceService
  ) {
    this.journeyService = journeyService;
    this.routeService = routeService;
    this.searchService = searchService;
    this.vehicleSequenceService = vehicleSequenceService;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<Journey> getJourney(@NonNull UUID id, @Nullable String ifModifiedSince) {
    // spring answers with 304 by itself if the If-Modified-Since header matches the last modified time
    var journey = this.journeyService.getJourney(id);
    return ResponseEntity.ok()
      .cacheControl(CacheControl.noCache())
      .lastModified(journey.lastModified())
      .body(journey.journey());
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<List<Journey>> getJourneys(@NonNull JourneyBatchRequest journeyBatchRequest) {
    return ResponseEntity.ok(this.journeyService.getJourneys(journeyBatchRequest.ids()));
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<List<ActiveJourney>> listActiveJourneys(@NonNull UUID serverId) {
    return ResponseEntity.ok(this.journeyService.listActiveJourneys(serverId));
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<JourneySummaryPage> searchJourneys(
    @NonNull UUID serverId,
    @Nullable LocalDate date,
    @Nullable String number,
    @Nullable String line,
    @Nullable String category,
    @Nullable Set<JourneyTransportType> types,
    @Nullable String cursor,
    @NonNull Integer limit
  ) {
    var page = this.searchService.searchByTransport(serverId, date, number, line, category, types, cursor, limit);
    return ResponseEntity.ok(page);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<JourneyPlayableEntryPage> listPlayableEntries(
    @NonNull UUID serverId,
    @Nullable LocalDateTime from,
    @Nullable LocalDateTime to,
    @Nullable String category,
    @Nullable Set<JourneyTransportType> types,
    @Nullable String cursor,
    @NonNull Integer limit
  ) {
    var page = this.searchService.listPlayableEntries(serverId, from, to, category, types, cursor, limit);
    return ResponseEntity.ok(page);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<JourneySummaryPage> searchJourneysByVehicles(
    @NonNull UUID serverId,
    @NonNull Set<UUID> railcarIds,
    @Nullable LocalDate date,
    @Nullable String category,
    @Nullable Set<JourneyTransportType> types,
    @Nullable String cursor,
    @NonNull Integer limit
  ) {
    var page = this.searchService.searchByRailcars(serverId, railcarIds, date, category, types, cursor, limit);
    return ResponseEntity.ok(page);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<VehicleSequence> getJourneyVehicles(@NonNull UUID id) {
    return ResponseEntity.ok(this.vehicleSequenceService.getVehicleSequence(id));
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<GeoJsonFeatureCollection> getJourneyRoute(
    @NonNull UUID id,
    @NonNull Boolean includeCancelled,
    @NonNull Boolean includeAdditional,
    @NonNull Boolean allowFallback
  ) {
    var route = this.routeService.getRoute(id, includeCancelled, includeAdditional, allowFallback);
    return ResponseEntity.ok(route);
  }
}
