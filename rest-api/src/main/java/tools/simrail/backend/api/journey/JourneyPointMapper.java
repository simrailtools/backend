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

import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.mapstruct.Named;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.simrail.backend.api.generated.openapi.model.JourneyPoint;
import tools.simrail.backend.api.generated.openapi.model.JourneyPointSummary;
import tools.simrail.backend.api.shared.CommonApiMapper;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.point.SimRailPoint;
import tools.simrail.backend.common.point.SimRailPointProvider;

/**
 * Resolves the points of journey events. Used by the MapStruct mappers of journeys and boards.
 */
@Component
public final class JourneyPointMapper {

  private final SimRailPointProvider pointProvider;
  private final CommonApiMapper commonApiMapper;

  @Autowired
  JourneyPointMapper(@NonNull SimRailPointProvider pointProvider, @NonNull CommonApiMapper commonApiMapper) {
    this.pointProvider = pointProvider;
    this.commonApiMapper = commonApiMapper;
  }

  /**
   * Get the point with the given id. Every point that is referenced by a journey event must be known.
   *
   * @param pointId the id of the point.
   * @return the point with the given id.
   * @throws IllegalStateException if no point with the given id is known.
   */
  public @NonNull SimRailPoint requirePoint(@NonNull UUID pointId) {
    return this.pointProvider.findPointByIntId(pointId)
      .orElseThrow(() -> new IllegalStateException("Journey event references unknown point " + pointId));
  }

  /**
   * Get the name of the point with the given id.
   *
   * @param pointId the id of the point.
   * @return the name of the point with the given id.
   */
  @Named("pointName")
  public @NonNull String pointName(@NonNull UUID pointId) {
    return this.requirePoint(pointId).name();
  }

  /**
   * Builds the point information of the given event.
   *
   * @param event the event to build the point information of.
   * @return the point information of the given event.
   */
  public @NonNull JourneyPoint toJourneyPoint(@NonNull JourneyPlanEvent event) {
    var point = this.requirePoint(event.pointId());
    return new JourneyPoint(
      point.id(),
      point.name(),
      this.commonApiMapper.toGeoPosition(point.position()),
      point.stopPlace(),
      event.inPlayableBorder());
  }

  /**
   * Builds the short point information of the given event.
   *
   * @param event the event to build the short point information of.
   * @return the short point information of the given event.
   */
  public @NonNull JourneyPointSummary toPointSummary(@NonNull JourneyPlanEvent event) {
    var point = this.requirePoint(event.pointId());
    return new JourneyPointSummary(point.id(), point.name(), event.inPlayableBorder());
  }
}
