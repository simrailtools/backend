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

package tools.simrail.backend.external.brouter;

import java.util.Locale;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import tools.simrail.backend.external.brouter.request.BRouterRouteRequest;

/**
 * Client for a BRouter instance, which calculates the routes along waypoints.
 */
public interface BRouterApiClient {

  /**
   * Requests the routing along the waypoints of the given request.
   *
   * @param request the request holding the routing options.
   * @return the routing output data in the requested format.
   */
  default @NonNull String route(@NonNull BRouterRouteRequest request) {
    var lonLats = request.positions().stream()
      .map(position -> position.longitude() + "," + position.latitude())
      .collect(Collectors.joining("|"));
    var format = request.outputFormat().name().toLowerCase(Locale.ROOT);
    return this.route(lonLats, request.profile(), request.alternativeMode().ordinal(), format);
  }

  /**
   * Requests the routing along the given waypoints, using the raw parameter values expected by BRouter.
   *
   * @param lonLats          the waypoints, formatted as {@code lon,lat} pairs separated by {@code |}.
   * @param profile          the profile to use for routing.
   * @param alternativeIndex the index of the alternative route to calculate, 0 for the default route.
   * @param format           the format to return the route data in.
   * @return the routing output data in the requested format.
   */
  @NonNull
  @GetExchange("/brouter")
  String route(
    @RequestParam("lonlats") @NonNull String lonLats,
    @RequestParam("profile") @NonNull String profile,
    @RequestParam("alternativeidx") int alternativeIndex,
    @RequestParam("format") @NonNull String format);
}
