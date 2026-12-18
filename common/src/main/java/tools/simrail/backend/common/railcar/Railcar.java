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

package tools.simrail.backend.common.railcar;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * A railcar (locomotive, wagon or multiple unit) that can drive in SimRail.
 *
 * @param id              the internal id of the railcar.
 * @param apiId           the id of the railcar used by the SimRail api.
 * @param displayName     the display name of the railcar.
 * @param name            the baptismal name of the locomotive or wagon, null if it has none.
 * @param requiredDlcId   the Steam id of the DLC that is required to use the railcar, null if no DLC is needed.
 * @param typeGroupId     the identifier of the group to which the railcar belongs.
 * @param designation     the designation of the railcar, for example its layout.
 * @param producer        the producer of the railcar.
 * @param productionYears the years in which the railcar was produced. Either a single year ({@code yyyy}) or a range
 *                        delimited by {@code -}, where the end is either a year ({@code yyyy}) or {@code Present} if
 *                        the railcar is still produced.
 * @param railcarType     the type of the railcar.
 * @param weight          the weight of the railcar, in tons.
 * @param length          the length of the railcar, in meters.
 * @param width           the width of the railcar, in meters.
 * @param maximumSpeed    the maximum speed of the railcar, in kilometers per hour.
 */
public record Railcar(
  @NonNull @JsonProperty("id") UUID id,
  @NonNull @JsonProperty("api_name") String apiId,
  @NonNull @JsonProperty("display_name") String displayName,
  @Nullable @JsonProperty("name") String name,
  @Nullable @JsonProperty("required_dlc_id") String requiredDlcId,
  @NonNull @JsonProperty("type_id") String typeGroupId,
  @NonNull @JsonProperty("designation") String designation,
  @NonNull @JsonProperty("producer") String producer,
  @NonNull @JsonProperty("production_years") String productionYears,
  @NonNull @JsonProperty("type") RailcarType railcarType,
  @JsonProperty("weight") double weight,
  @JsonProperty("length") double length,
  @JsonProperty("width") double width,
  @JsonProperty("max_speed") int maximumSpeed
) {

}
