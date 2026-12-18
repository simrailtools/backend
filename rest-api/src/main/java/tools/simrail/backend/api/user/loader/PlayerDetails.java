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

package tools.simrail.backend.api.user.loader;

import java.net.URI;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;
import tools.jackson.databind.node.ObjectNode;
import tools.simrail.backend.external.playerdb.model.PlayerDbResponseWrapper;

/**
 * The details of a player that PlayerDB returned for a successful lookup.
 *
 * @param id        the platform-specific id of the player.
 * @param username  the display name of the player.
 * @param avatarUrl the url of the avatar image of the player.
 * @param metadata  the platform-specific metadata of the player, null if not returned.
 */
record PlayerDetails(
  @NonNull String id,
  @NonNull String username,
  @NonNull URI avatarUrl,
  @Nullable ObjectNode metadata
) {

  /**
   * Extracts the player details from the given successful PlayerDB response.
   *
   * @param response the successful response of PlayerDB.
   * @return the details of the player in the given response.
   * @throws IllegalStateException if the response is missing required player data.
   */
  static @NonNull PlayerDetails of(@NonNull PlayerDbResponseWrapper response) {
    var player = response.data() == null ? null : response.data().player();
    if (player == null || player.avatarUrl() == null) {
      throw new IllegalStateException("PlayerDB returned incomplete player data");
    }

    return new PlayerDetails(player.id(), player.username(), URI.create(player.avatarUrl()), player.metadata());
  }

  /**
   * Get the text value of the given metadata field.
   *
   * @param field the name of the metadata field.
   * @return the text value of the given metadata field, null if the field is missing or empty.
   */
  @Nullable String metadataText(@NonNull String field) {
    if (this.metadata == null) {
      return null;
    }

    var value = this.metadata.path(field).stringValue(null);
    return StringUtils.hasLength(value) ? value : null;
  }
}
