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
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;
import tools.simrail.backend.api.generated.openapi.model.UserDetails;
import tools.simrail.backend.api.generated.openapi.model.UserPlatform;
import tools.simrail.backend.external.playerdb.PlayerDbApiClient;
import tools.simrail.backend.external.playerdb.model.PlayerDbResponseWrapper;

/**
 * Loads the details of Xbox users from PlayerDB.
 */
@Component
final class XboxUserDetailsLoader implements UserDetailsLoader {

  private static final Pattern XUID_PATTERN = Pattern.compile("^\\d{15,16}$");
  private static final String PROFILE_URL_PREFIX = "https://xbox.com/play/user/";

  private final PlayerDbApiClient playerDbApiClient;

  @Autowired
  XboxUserDetailsLoader(@NonNull PlayerDbApiClient playerDbApiClient) {
    this.playerDbApiClient = playerDbApiClient;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull UserPlatform platform() {
    return UserPlatform.XBOX;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull Optional<UserDetails> load(@NonNull String xuid) {
    if (!XUID_PATTERN.matcher(xuid).matches()) {
      throw new IllegalArgumentException("Invalid xuid: " + xuid);
    }

    var response = this.playerDbApiClient.getXboxPlayer(xuid);
    return switch (response.code()) {
      case PlayerDbResponseWrapper.RESPONSE_CODE_SUCCESS -> Optional.of(this.toUserDetails(xuid, response));
      case PlayerDbResponseWrapper.RESPONSE_CODE_XBOX_NOT_FOUND -> Optional.empty();
      case null, default -> throw new IllegalStateException("PlayerDB returned error code " + response.code());
    };
  }

  /**
   * Converts the given successful PlayerDB response into the details of the Xbox user.
   *
   * @param xuid     the xuid of the user.
   * @param response the successful PlayerDB response for the user.
   * @return the details of the Xbox user.
   */
  private @NonNull UserDetails toUserDetails(@NonNull String xuid, @NonNull PlayerDbResponseWrapper response) {
    var player = PlayerDetails.of(response);
    var location = player.metadataText("location");
    var encodedUsername = UriUtils.encodePathSegment(player.username(), StandardCharsets.UTF_8);
    var profileUrl = URI.create(PROFILE_URL_PREFIX + encodedUsername);
    return new UserDetails(xuid, UserPlatform.XBOX, player.username(), profileUrl, player.avatarUrl(), location);
  }
}
