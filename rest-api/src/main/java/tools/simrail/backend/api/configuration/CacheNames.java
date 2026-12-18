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

package tools.simrail.backend.api.configuration;

/**
 * The names of the caffeine caches of the api, for use in {@code @Cacheable} annotations. Each name has a matching
 * cache bean in {@link CacheConfiguration}.
 */
public final class CacheNames {

  /**
   * Cache for all server records, the online state is not cached as it is read from the live data.
   */
  public static final String SERVERS = "server_cache";
  /**
   * Cache for point search results (by name and by position).
   */
  public static final String POINT_SEARCH = "point_search_cache";

  /**
   * Cache for journey details.
   */
  public static final String JOURNEYS = "journey_cache";
  /**
   * Cache for the vehicle sequences of journeys.
   */
  public static final String VEHICLE_SEQUENCES = "vehicle_sequence_cache";
  /**
   * Cache for the routes (polylines) of journeys.
   */
  public static final String JOURNEY_ROUTES = "journey_route_cache";
  /**
   * Cache for the polylines along a list of waypoints, these only change when the map changes.
   */
  public static final String ROUTE_POLYLINES = "route_polyline_cache";
  /**
   * Cache for board entries.
   */
  public static final String BOARDS = "boards_cache";

  private CacheNames() {
    throw new UnsupportedOperationException();
  }
}
