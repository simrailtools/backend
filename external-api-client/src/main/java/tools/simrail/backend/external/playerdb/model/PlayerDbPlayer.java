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

package tools.simrail.backend.external.playerdb.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.node.ObjectNode;

/**
 * The data of a player returned by the PlayerDB api.
 *
 * @param id        the platform-specific id of the player.
 * @param username  the display name of the player.
 * @param avatarUrl the url to the player avatar image.
 * @param metadata  additional, platform-specific metadata returned by the api.
 */
public record PlayerDbPlayer(
  @JsonProperty("id") String id,
  @JsonProperty("username") String username,
  @JsonProperty("avatar") @Nullable String avatarUrl,
  @JsonProperty("meta") @Nullable ObjectNode metadata
) {

  /**
   * Wrapper object returned by the api around the actual player data.
   *
   * @param player the data of the player, null if the player could not be resolved.
   * @param status the status returned by the api, not present on all responses.
   */
  public record Wrapper(
    @JsonProperty("player") @Nullable PlayerDbPlayer player,
    @JsonProperty("status") @Nullable Integer status
  ) {

  }
}
