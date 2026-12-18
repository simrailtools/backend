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

package tools.simrail.backend.external.steam;

import com.github.tomakehurst.wiremock.client.WireMock;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.simrail.backend.external.steam.model.SteamAchievementPercentage;
import tools.simrail.backend.external.steam.model.SteamUserStats;
import tools.simrail.backend.external.steam.model.SteamUserSummary;
import tools.simrail.backend.external.support.ExternalApiClientTest;

class SteamApiClientTest extends ExternalApiClientTest {

  @Autowired
  private SteamApiClient client;

  @Test
  void playerSummariesAreRequestedWithCommaSeparatedIdsAndApiKey() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/ISteamUser/GetPlayerSummaries/v0002"))
      .withQueryParam("steamids", WireMock.equalTo("76561198342066455,76561198056123800"))
      .withQueryParam("key", WireMock.equalTo("test-steam-key"))
      .willReturn(WireMock.okJson("""
        {
          "response": {
            "players": [
              {
                "steamid": "76561198342066455",
                "communityvisibilitystate": 3,
                "profilestate": 1,
                "personaname": "derklaro",
                "profileurl": "https://steamcommunity.com/id/derklaro/",
                "avatar": "https://avatars.steamstatic.com/abc.jpg",
                "avatarmedium": "https://avatars.steamstatic.com/abc_medium.jpg",
                "avatarfull": "https://avatars.steamstatic.com/abc_full.jpg",
                "avatarhash": "abc",
                "loccountrycode": "DE"
              },
              {
                "steamid": "76561198056123800",
                "communityvisibilitystate": 1,
                "profilestate": 0,
                "personaname": "private",
                "profileurl": "https://steamcommunity.com/profiles/76561198056123800/",
                "avatar": "https://avatars.steamstatic.com/def.jpg",
                "avatarmedium": "https://avatars.steamstatic.com/def_medium.jpg",
                "avatarfull": "https://avatars.steamstatic.com/def_full.jpg",
                "avatarhash": "def"
              }
            ]
          }
        }
        """)));

    var players = this.client.getPlayerSummaries(List.of("76561198342066455", "76561198056123800"))
      .response()
      .players();
    Assertions.assertThat(players).containsExactly(
      new SteamUserSummary(
        "76561198342066455",
        "derklaro",
        "DE",
        null,
        "https://steamcommunity.com/id/derklaro/",
        true,
        true,
        "abc",
        "https://avatars.steamstatic.com/abc.jpg",
        "https://avatars.steamstatic.com/abc_medium.jpg",
        "https://avatars.steamstatic.com/abc_full.jpg"),
      new SteamUserSummary(
        "76561198056123800",
        "private",
        null,
        null,
        "https://steamcommunity.com/profiles/76561198056123800/",
        false,
        false,
        "def",
        "https://avatars.steamstatic.com/def.jpg",
        "https://avatars.steamstatic.com/def_medium.jpg",
        "https://avatars.steamstatic.com/def_full.jpg"));
  }

  @Test
  void userStatsAreDecoded() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/ISteamUserStats/GetUserStatsForGame/v0002"))
      .withQueryParam("appid", WireMock.equalTo("1422130"))
      .withQueryParam("steamid", WireMock.equalTo("76561198342066455"))
      .withQueryParam("key", WireMock.equalTo("test-steam-key"))
      .willReturn(WireMock.okJson("""
        {
          "playerstats": {
            "steamID": "76561198342066455",
            "gameName": "SimRail",
            "stats": [{"name": "distance", "value": 1234}],
            "achievements": [{"name": "first_ride", "achieved": 1}, {"name": "night_shift", "achieved": 0}]
          }
        }
        """)));

    var stats = this.client.getUserStats("1422130", "76561198342066455").stats();
    Assertions.assertThat(stats.userId()).isEqualTo("76561198342066455");
    Assertions.assertThat(stats.gameName()).isEqualTo("SimRail");
    Assertions.assertThat(stats.stats()).containsExactly(new SteamUserStats.Stat("distance", 1234));
    Assertions.assertThat(stats.achievements()).containsExactly(
      new SteamUserStats.Achievement("first_ride", true),
      new SteamUserStats.Achievement("night_shift", false));
  }

  @Test
  void globalAchievementProgressIsDecoded() {
    this.upstream.stubFor(
      WireMock.get(WireMock.urlPathEqualTo("/ISteamUserStats/GetGlobalAchievementPercentagesForApp/v0002"))
        .withQueryParam("gameid", WireMock.equalTo("1422130"))
        .willReturn(WireMock.okJson("""
          {"achievementpercentages": {"achievements": [{"name": "first_ride", "percent": 87.5}]}}
          """)));
    var achievements = this.client.getGlobalAchievementProgress("1422130").response().achievements();
    Assertions.assertThat(achievements).containsExactly(new SteamAchievementPercentage("first_ride", 87.5));
  }
}
