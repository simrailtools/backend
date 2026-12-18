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

package tools.simrail.backend.api.railcar;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.mapstruct.Named;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import tools.simrail.backend.api.generated.openapi.model.Railcar;
import tools.simrail.backend.api.shared.ContentETag;
import tools.simrail.backend.common.railcar.RailcarProvider;
import tools.simrail.backend.common.railcar.RailcarType;

/**
 * All railcars as api models. The railcars are static data that only changes with a new release, so they are mapped
 * once on startup and share a single entity tag.
 */
@Component
public final class RailcarCatalog {

  // method name for finding railcars in mappers
  public static final String RAILCAR_BY_ID = "railcarById";

  private final String etag;
  private final List<Railcar> railcars;
  private final Map<UUID, Railcar> railcarsById;
  private final Map<String, Railcar> railcarsBySimRailId;

  @Autowired
  RailcarCatalog(
    @NonNull JsonMapper jsonMapper,
    @NonNull RailcarApiMapper railcarMapper,
    @NonNull RailcarProvider railcarProvider
  ) {
    this.railcars = Arrays.stream(RailcarType.values())
      .flatMap(type -> railcarProvider.findRailcarsByType(type).stream())
      .map(railcarMapper::toRailcar)
      .sorted(Comparator.comparing(Railcar::id))
      .toList();
    this.railcarsById = this.railcars.stream()
      .collect(Collectors.toUnmodifiableMap(Railcar::id, Function.identity()));
    this.railcarsBySimRailId = this.railcars.stream()
      .collect(Collectors.toUnmodifiableMap(Railcar::simRailId, Function.identity()));
    this.etag = ContentETag.of(jsonMapper, this.railcars);
  }

  /**
   * Get the entity tag of the catalog, which changes whenever any railcar changes.
   *
   * @return the entity tag of the catalog.
   */
  public @NonNull String etag() {
    return this.etag;
  }

  /**
   * Get all railcars, ordered by their id.
   *
   * @return all railcars, ordered by their id.
   */
  public @NonNull List<Railcar> railcars() {
    return this.railcars;
  }

  /**
   * Finds the railcar with the given id.
   *
   * @param id the id of the railcar.
   * @return the railcar with the given id, empty if no such railcar exists.
   */
  public @NonNull Optional<Railcar> findById(@NonNull UUID id) {
    return Optional.ofNullable(this.railcarsById.get(id));
  }

  /**
   * Get the railcar with the given id, for use in mappers. Callers must ensure that the railcar exists.
   *
   * @param id the id of the railcar.
   * @return the railcar with the given id.
   * @throws IllegalArgumentException if no railcar with the given id exists.
   */
  @Named(RAILCAR_BY_ID)
  public @NonNull Railcar getById(@NonNull UUID id) {
    return this.findById(id).orElseThrow(() -> new IllegalArgumentException("Unknown railcar " + id));
  }

  /**
   * Finds the railcars with the given ids, unknown ids are ignored.
   *
   * @param ids the ids of the railcars.
   * @return the railcars with the given ids that exist.
   */
  public @NonNull List<Railcar> findByIds(@NonNull Collection<UUID> ids) {
    return ids.stream().map(this::findById).flatMap(Optional::stream).toList();
  }

  /**
   * Finds the railcar with the given SimRail id.
   *
   * @param simRailId the id that SimRail uses for the railcar.
   * @return the railcar with the given SimRail id, empty if no such railcar exists.
   */
  public @NonNull Optional<Railcar> findBySimRailId(@NonNull String simRailId) {
    return Optional.ofNullable(this.railcarsBySimRailId.get(simRailId));
  }
}
