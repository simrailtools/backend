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

package tools.simrail.backend.external.steam.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * The summary data returned about a player from the steam web api endpoint.
 *
 * @param id                      the steam id of the user.
 * @param displayName             the display name of the player.
 * @param countryCode             the country code where the player lives.
 * @param stateCode               the state code where the player lives.
 * @param communityProfileUrl     url to the player steam community profile page.
 * @param communityProfileSetup   indicates if the user has a community profile set up.
 * @param communityProfileVisible indicates if the community profile of the user is publicly visible.
 * @param avatarHash              the hash of the avatar used by the profile.
 * @param avatarSmallUrl          url to the player avatar image in 32x32 ratio.
 * @param avatarMediumUrl         url to the player avatar image in 64x64 ratio.
 * @param avatarFullUrl           url to the player avatar image in 184x184 ratio.
 */
public record SteamUserSummary(
  String id,
  String displayName,
  @Nullable String countryCode,
  @Nullable String stateCode,
  String communityProfileUrl,
  boolean communityProfileSetup,
  boolean communityProfileVisible,
  String avatarHash,
  String avatarSmallUrl,
  String avatarMediumUrl,
  String avatarFullUrl
) {

  /**
   * The community visibility state that indicates a public profile.
   */
  private static final int VISIBILITY_STATE_PUBLIC = 3;

  /**
   * Creates a user summary from the api representation, which encodes the profile states as numbers.
   *
   * @param id                       the steam id of the user.
   * @param displayName              the display name of the player.
   * @param countryCode              the country code where the player lives.
   * @param stateCode                the state code where the player lives.
   * @param communityProfileUrl      url to the player steam community profile page.
   * @param profileState             {@code 1} if the user has a community profile set up, {@code 0} otherwise.
   * @param communityVisibilityState {@code 3} if the community profile is public, {@code 1} if it is private.
   * @param avatarHash               the hash of the avatar used by the profile.
   * @param avatarSmallUrl           url to the player avatar image in 32x32 ratio.
   * @param avatarMediumUrl          url to the player avatar image in 64x64 ratio.
   * @param avatarFullUrl            url to the player avatar image in 184x184 ratio.
   * @return the user summary created from the given api values.
   */
  @JsonCreator
  public static @NonNull SteamUserSummary fromApi(
    @JsonProperty("steamid") String id,
    @JsonProperty("personaname") String displayName,
    @JsonProperty("loccountrycode") @Nullable String countryCode,
    @JsonProperty("locstatecode") @Nullable String stateCode,
    @JsonProperty("profileurl") String communityProfileUrl,
    @JsonProperty("profilestate") int profileState,
    @JsonProperty("communityvisibilitystate") int communityVisibilityState,
    @JsonProperty("avatarhash") String avatarHash,
    @JsonProperty("avatar") String avatarSmallUrl,
    @JsonProperty("avatarmedium") String avatarMediumUrl,
    @JsonProperty("avatarfull") String avatarFullUrl
  ) {
    return new SteamUserSummary(
      id,
      displayName,
      countryCode,
      stateCode,
      communityProfileUrl,
      profileState == 1,
      communityVisibilityState == VISIBILITY_STATE_PUBLIC,
      avatarHash,
      avatarSmallUrl,
      avatarMediumUrl,
      avatarFullUrl);
  }
}
