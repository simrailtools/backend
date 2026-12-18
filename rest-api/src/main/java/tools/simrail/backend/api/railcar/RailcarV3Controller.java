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

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import tools.simrail.backend.api.error.ResourceNotFoundException;
import tools.simrail.backend.api.generated.openapi.api.RailcarsV3Api;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;
import tools.simrail.backend.api.generated.openapi.model.IdBatchRequest;
import tools.simrail.backend.api.generated.openapi.model.Railcar;

/**
 * Implementation of the railcar routes. Conditional requests ({@code If-None-Match}) are answered by Spring MVC based
 * on the entity tag of the response, so the header parameter is not evaluated here.
 */
@RestController
final class RailcarV3Controller implements RailcarsV3Api {

  private final RailcarCatalog railcarCatalog;

  @Autowired
  RailcarV3Controller(@NonNull RailcarCatalog railcarCatalog) {
    this.railcarCatalog = railcarCatalog;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<List<Railcar>> listRailcars(@Nullable String ifNoneMatch) {
    return ResponseEntity.ok().eTag(this.railcarCatalog.etag()).body(this.railcarCatalog.railcars());
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<Railcar> getRailcar(@NonNull UUID id, @Nullable String ifNoneMatch) {
    return this.railcarCatalog.findById(id)
      .map(railcar -> ResponseEntity.ok().eTag(this.railcarCatalog.etag()).body(railcar))
      .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RAILCAR_NOT_FOUND, "Railcar", id));
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<Railcar> getRailcarBySimRailId(@NonNull String simRailId) {
    return this.railcarCatalog.findBySimRailId(simRailId)
      .map(ResponseEntity::ok)
      .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RAILCAR_NOT_FOUND, "Railcar", simRailId));
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<List<Railcar>> getRailcars(@NonNull IdBatchRequest idBatchRequest) {
    return ResponseEntity.ok(this.railcarCatalog.findByIds(idBatchRequest.ids()));
  }
}
