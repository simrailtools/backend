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

package tools.simrail.backend.external.srpanel.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Information about a dispatch post that is playable in SimRail.
 *
 * @param id                the id of the dispatch post. This is a fully encoded mongo id.
 * @param stationName       the full name of the station associated with the dispatch post.
 * @param stationPrefix     the prefix of the station associated with the dispatch post, for example used for signals.
 * @param difficulty        the difficulty of the dispatch post. Number from 1 (easy) to 5 (very difficult).
 * @param positionLatitude  the latitude of the position of the dispatch post building.
 * @param positionLongitude the longitude of the position of the dispatch post building.
 * @param image1Url         the first picture of the station.
 * @param image2Url         the second picture of the station.
 * @param image3Url         the third picture of the station.
 * @param dispatchers       the current dispatchers of the station. Currently only one player can dispatch a station.
 */
public record SimRailPanelDispatchPost(
  @JsonProperty("id") String id,
  @JsonProperty("Name") String stationName,
  @JsonProperty("Prefix") String stationPrefix,
  @JsonProperty("DifficultyLevel") int difficulty,
  @JsonProperty("Latititude") double positionLatitude,
  @JsonProperty("Longitude") double positionLongitude,
  @JsonProperty("MainImageURL") @Nullable String image1Url,
  @JsonProperty("AdditionalImage1URL") @Nullable String image2Url,
  @JsonProperty("AdditionalImage2URL") @Nullable String image3Url,
  @JsonProperty("DispatchedBy") @Nullable List<Dispatcher> dispatchers
) {

  /**
   * Information about the person that is currently dispatching the station.
   *
   * @param steamId the steam user identifier of the player that is dispatching the station.
   * @param xboxId  the xbox user identifier of the player that is dispatching the station.
   */
  public record Dispatcher(
    @JsonProperty("SteamId") @Nullable String steamId,
    @JsonProperty("XboxId") @Nullable String xboxId
  ) {

  }
}
