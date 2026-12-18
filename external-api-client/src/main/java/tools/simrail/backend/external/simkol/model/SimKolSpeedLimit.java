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

package tools.simrail.backend.external.simkol.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * A speed limit that applies to a section of a track.
 *
 * @param direction  the identifier of the track direction. N for northbound, P for southbound.
 * @param lineNumber the identifier of the track in the local section.
 * @param axisStart  the start point of the axis, given in kilometer from the track start point.
 * @param axisEnd    the end point of the axis, given in kilometer from the track start point.
 * @param speedLimit the allowed speed on the track.
 */
public record SimKolSpeedLimit(
  @JsonProperty("track") String direction,
  @JsonProperty("lineNo") String lineNumber,
  @JsonProperty("axisStart") String axisStart,
  @JsonProperty("axisEnd") String axisEnd,
  @JsonProperty("vMax") int speedLimit
) {

}
