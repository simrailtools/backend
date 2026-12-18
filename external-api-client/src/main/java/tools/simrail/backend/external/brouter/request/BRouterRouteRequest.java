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

package tools.simrail.backend.external.brouter.request;

import java.util.List;
import org.jspecify.annotations.NonNull;

/**
 * A request to calculate the route along the given waypoints.
 *
 * @param positions       the positions of the waypoints on the route.
 * @param profile         the profile to use for routing.
 * @param alternativeMode the alternative routing mode to use.
 * @param outputFormat    the format to return the data in.
 */
public record BRouterRouteRequest(
  @NonNull List<GeoPosition> positions,
  @NonNull String profile,
  @NonNull AlternativeMode alternativeMode,
  @NonNull OutputFormat outputFormat
) {

  /**
   * The output format of the routing data.
   */
  public enum OutputFormat {

    /**
     * Output the data in Keyhole Markup Language.
     */
    KML,
    /**
     * Output the data in GPS Exchange Format.
     */
    GPX,
    /**
     * Output the data in GeoJson format.
     */
    GEOJSON,
  }

  /**
   * Which alternative routing mode to use. The ordinal of the mode is the alternative index sent to BRouter.
   */
  public enum AlternativeMode {

    /**
     * Default routing engine.
     */
    DEFAULT,
    /**
     * First alternative routing engine.
     */
    FIRST_ALTERNATIVE,
    /**
     * Second alternative routing engine.
     */
    SECOND_ALTERNATIVE,
    /**
     * Third alternative routing engine.
     */
    THIRD_ALTERNATIVE,
  }

  /**
   * A geo position.
   *
   * @param latitude  the latitude of the position.
   * @param longitude the longitude of the position.
   */
  public record GeoPosition(double latitude, double longitude) {

  }
}
