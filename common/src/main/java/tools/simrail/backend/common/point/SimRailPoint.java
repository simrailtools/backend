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

package tools.simrail.backend.common.point;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * A single point (station, stop place, junction, ...) on the SimRail map.
 *
 * @param name                  the display name of the point.
 * @param id                    the internal id of the point.
 * @param pointNames            the names used by SimRail that all map to this point, contains at least one element.
 * @param prefix                the prefix of the point, used for example as a prefix for signal names.
 * @param maxSpeed              the maximum speed of trains at this point.
 * @param stopPlace             if the point is a stop place (point to stop without switches) instead of a station.
 * @param assumeCorrectPlatform if the correct platform can be assumed if no platform signal mapping is found for the
 *                              point. Useful if multiple platforms can reach the same signals, which makes a stable
 *                              mapping impossible. Stop places have this assumption enabled automatically.
 * @param country               the ISO 3166-1 alpha-3 code of the country where the point is located.
 * @param osmNodeId             the id of the OSM node of the point.
 * @param position              the center position (or similar) of the point.
 * @param boundingBox           the bounding box of the point.
 */
public record SimRailPoint(
  @NonNull @JsonProperty("name") String name,
  @NonNull @JsonProperty("id") UUID id,
  @NonNull @JsonProperty("names") Set<String> pointNames,
  @Nullable @JsonProperty("prefix") String prefix,
  @JsonProperty("max_speed") int maxSpeed,
  @JsonProperty("stop_place") boolean stopPlace,
  @JsonProperty("assume_correct_platform") boolean assumeCorrectPlatform,
  @NonNull @JsonProperty("country") String country,
  @JsonProperty("osm_id") long osmNodeId,
  @NonNull @JsonProperty("position") SimRailPointPosition position,
  @NonNull @JsonProperty("bb") @JsonDeserialize(using = SimRailPointBBDeserializer.class) OptimizedBoundingBox boundingBox
) {

}
