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
import org.jspecify.annotations.Nullable;

/**
 * Information about the current activity of a user on the official SimRail servers.
 *
 * @param steamUserId       the steam id of the user to which this data belongs.
 * @param currentState      the current state of the user, {@link State#NONE} if the api did not return a state.
 * @param currentServerCode the code of the server on which the player is playing, null if the player is not playing.
 * @param currentDetailData detailed information about the current player state, null if the player is not playing.
 */
public record SimRailPanelUserInfo(
  @JsonProperty("SteamId") String steamUserId,
  @JsonProperty("UserType") State currentState,
  @JsonProperty("ServerCode") @Nullable String currentServerCode,
  @JsonProperty("AdditionalInformation") @Nullable DetailData currentDetailData
) {

  /**
   * Applies the fallback state if the api did not return a state.
   */
  public SimRailPanelUserInfo {
    if (currentState == null) {
      currentState = State.NONE;
    }
  }

  /**
   * The possible states of a user.
   */
  public enum State {

    /**
     * The user is currently not playing on any server.
     */
    NONE,
    /**
     * The user is currently driving a train on a server.
     */
    @JsonProperty("driver")
    DRIVER,
    /**
     * The user is currently dispatching a station on a server.
     */
    @JsonProperty("dispatcher")
    DISPATCHER,
  }

  /**
   * Detailed information about the current player activity.
   *
   * @param trainNumber      the number of the train that is driven by the player, only present if driving a train.
   * @param dispatchPostName the name of the dispatch post dispatched by the player, only present if dispatching.
   */
  public record DetailData(
    @JsonProperty("TrainNoLocal") @Nullable String trainNumber,
    @JsonProperty("StationName") @Nullable String dispatchPostName
  ) {

  }
}
