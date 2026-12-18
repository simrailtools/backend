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

package tools.simrail.backend.external.playerdb;

import com.github.tomakehurst.wiremock.client.WireMock;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.simrail.backend.external.playerdb.model.PlayerDbResponseWrapper;
import tools.simrail.backend.external.support.ExternalApiClientTest;

class PlayerDbApiClientTest extends ExternalApiClientTest {

  @Autowired
  private PlayerDbApiClient client;

  @Test
  void steamPlayerIsDecodedAndUserAgentIsSent() {
    this.upstream.stubFor(WireMock.get("/api/player/steam/76561198342066455")
      .withHeader("User-Agent", WireMock.equalTo("SimRailInformationTools Backend (Test)"))
      .willReturn(WireMock.okJson("""
        {
          "code": "player.found",
          "message": "Successfully found player by given ID.",
          "data": {
            "player": {
              "id": "76561198342066455",
              "username": "derklaro",
              "avatar": "https://avatars.steamstatic.com/abc_full.jpg",
              "meta": {"loccountrycode": "DE"}
            }
          },
          "success": true
        }
        """)));

    var response = this.client.getSteamPlayer("76561198342066455");
    Assertions.assertThat(response.code()).isEqualTo(PlayerDbResponseWrapper.RESPONSE_CODE_SUCCESS);

    var player = response.data().player();
    Assertions.assertThat(player.id()).isEqualTo("76561198342066455");
    Assertions.assertThat(player.username()).isEqualTo("derklaro");
    Assertions.assertThat(player.avatarUrl()).isEqualTo("https://avatars.steamstatic.com/abc_full.jpg");
    Assertions.assertThat(player.metadata().path("loccountrycode").asString()).isEqualTo("DE");
  }

  @Test
  void errorResponseIsDecodedInsteadOfThrown() {
    this.upstream.stubFor(WireMock.get("/api/player/steam/76561197960265728")
      .willReturn(WireMock.aResponse()
        .withStatus(400)
        .withHeader("Content-Type", "application/json")
        .withBody("""
          {"code": "steam.invalid_id", "message": "Invalid SteamID", "data": {}, "success": false, "error": true}
          """)));

    var response = this.client.getSteamPlayer("76561197960265728");
    Assertions.assertThat(response.code()).isEqualTo(PlayerDbResponseWrapper.RESPONSE_CODE_STEAM_ID_INVALID);
    Assertions.assertThat(response.data()).isNotNull();
    Assertions.assertThat(response.data().player()).isNull();
  }

  @Test
  void xboxPlayerIsDecoded() {
    this.upstream.stubFor(WireMock.get("/api/player/xbox/2535457121968519")
      .willReturn(WireMock.okJson("""
        {
          "code": "player.found",
          "data": {
            "player": {
              "id": "2535457121968519",
              "username": "derklaro7460",
              "avatar": "https://images-eds-ssl.xboxlive.com/image?url=abc&format=png&h=180&w=180",
              "meta": {"location": ""}
            }
          }
        }
        """)));

    var player = this.client.getXboxPlayer("2535457121968519").data().player();
    Assertions.assertThat(player.id()).isEqualTo("2535457121968519");
    Assertions.assertThat(player.username()).isEqualTo("derklaro7460");
    Assertions.assertThat(player.metadata().path("location").isString()).isTrue();
  }
}
