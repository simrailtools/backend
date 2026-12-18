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
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.simrail.backend.api.generated.openapi.model.UserDetails;
import tools.simrail.backend.api.generated.openapi.model.UserPlatform;
import tools.simrail.backend.external.playerdb.PlayerDbApiClient;
import tools.simrail.backend.external.playerdb.model.PlayerDbResponseWrapper;

/**
 * Loads the details of Steam users from PlayerDB.
 */
@Component
final class SteamUserDetailsLoader implements UserDetailsLoader {

  private static final String PROFILE_URL_PREFIX = "https://steamcommunity.com/profiles/";
  private static final Pattern STEAM_ID64_PATTERN = Pattern.compile("^7656119\\d{10}$");

  private final PlayerDbApiClient playerDbApiClient;

  @Autowired
  SteamUserDetailsLoader(@NonNull PlayerDbApiClient playerDbApiClient) {
    this.playerDbApiClient = playerDbApiClient;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull UserPlatform platform() {
    return UserPlatform.STEAM;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull Optional<UserDetails> load(@NonNull String steamId) {
    if (!STEAM_ID64_PATTERN.matcher(steamId).matches()) {
      throw new IllegalArgumentException("Invalid steam id: " + steamId);
    }

    var response = this.playerDbApiClient.getSteamPlayer(steamId);
    return switch (response.code()) {
      case PlayerDbResponseWrapper.RESPONSE_CODE_SUCCESS -> Optional.of(this.toUserDetails(steamId, response));
      case PlayerDbResponseWrapper.RESPONSE_CODE_STEAM_ID_INVALID -> Optional.empty();
      case null, default -> throw new IllegalStateException("PlayerDB returned error code " + response.code());
    };
  }

  /**
   * Converts the given successful PlayerDB response into the details of the Steam user.
   *
   * @param steamId  the SteamID64 of the user.
   * @param response the successful PlayerDB response for the user.
   * @return the details of the Steam user.
   */
  private @NonNull UserDetails toUserDetails(@NonNull String steamId, @NonNull PlayerDbResponseWrapper response) {
    var player = PlayerDetails.of(response);
    var profileUrl = URI.create(PROFILE_URL_PREFIX + player.id());
    var location = player.metadataText("loccountrycode");
    return new UserDetails(steamId, UserPlatform.STEAM, player.username(), profileUrl, player.avatarUrl(), location);
  }
}
