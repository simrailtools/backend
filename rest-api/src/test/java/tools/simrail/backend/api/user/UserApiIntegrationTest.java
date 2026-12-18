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

package tools.simrail.backend.api.user;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.wiremock.spring.InjectWireMock;
import tools.simrail.backend.api.support.IntegrationTest;

class UserApiIntegrationTest extends IntegrationTest {

  @InjectWireMock(PLAYER_DB_MOCK)
  private WireMockServer playerDb;

  private void stubPlayer(String platform, String id, String username, String metadata) {
    this.playerDb.stubFor(
      WireMock.get(WireMock.urlPathEqualTo("/api/player/" + platform + "/" + id)).willReturn(WireMock.okJson("""
        {
          "code": "player.found",
          "data": {
            "player": {
              "id": "%s",
              "username": "%s",
              "avatar": "https://avatars.example.com/%s.jpg",
              "meta": %s
            }
          }
        }
        """.formatted(id, username, id, metadata))));
  }

  private void stubError(String platform, String id, String errorCode) {
    this.playerDb.stubFor(
      WireMock.get(WireMock.urlPathEqualTo("/api/player/" + platform + "/" + id)).willReturn(WireMock.aResponse()
        .withStatus(400)
        .withHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
        .withBody("""
          {"code": "%s", "data": {}}
          """.formatted(errorCode))));
  }

  @Test
  void resolvesSteamAndXboxUsers() {
    this.stubPlayer("steam", "76561198000000001", "SteamDriver", """
      {"loccountrycode": "DE"}
      """);
    this.stubPlayer("xbox", "2535400000000001", "Xbox Driver", "{}");

    var request = this.mvc.post()
      .uri("/sit-users/v3/batch")
      .contentType(MediaType.APPLICATION_JSON)
      .content("""
        {"users": [{"id": "76561198000000001", "platform": "STEAM"}, {"id": "2535400000000001", "platform": "XBOX"}]}
        """);
    Assertions.assertThat(request)
      .hasStatusOk()
      .bodyJson()
      .isLenientlyEqualTo("""
        [
          {
            "id": "76561198000000001",
            "platform": "STEAM",
            "name": "SteamDriver",
            "profileUrl": "https://steamcommunity.com/profiles/76561198000000001",
            "avatarUrl": "https://avatars.example.com/76561198000000001.jpg",
            "location": "DE"
          },
          {
            "id": "2535400000000001",
            "platform": "XBOX",
            "name": "Xbox Driver",
            "profileUrl": "https://xbox.com/play/user/Xbox%20Driver",
            "avatarUrl": "https://avatars.example.com/2535400000000001.jpg"
          }
        ]
        """);
  }

  @Test
  void unknownAndInvalidUsersAreIgnored() {
    this.stubError("steam", "76561198000000002", "steam.invalid_id");
    this.stubError("xbox", "2535400000000002", "xbox.not_found");

    var request = this.mvc.post()
      .uri("/sit-users/v3/batch")
      .contentType(MediaType.APPLICATION_JSON)
      .content("""
        {
          "users": [
            {"id": "76561198000000002", "platform": "STEAM"},
            {"id": "2535400000000002", "platform": "XBOX"},
            {"id": "not-a-steam-id", "platform": "STEAM"}
          ]
        }
        """);
    for (var attempt = 0; attempt < 2; attempt++) {
      Assertions.assertThat(request)
        .hasStatusOk()
        .bodyJson()
        .isLenientlyEqualTo("[]");
    }

    this.playerDb.verify(1, WireMock.getRequestedFor(WireMock.urlPathEqualTo("/api/player/steam/76561198000000002")));
    this.playerDb.verify(1, WireMock.getRequestedFor(WireMock.urlPathEqualTo("/api/player/xbox/2535400000000002")));
    this.playerDb.verify(0, WireMock.getRequestedFor(WireMock.urlPathEqualTo("/api/player/steam/not-a-steam-id")));
  }

  @Test
  void emptyBatchIsRejected() {
    var request = this.mvc.post()
      .uri("/sit-users/v3/batch")
      .contentType(MediaType.APPLICATION_JSON)
      .content("""
        {"users": []}
        """);
    Assertions.assertThat(request)
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST", "errors": [{"field": "users"}]}
        """);
  }
}
