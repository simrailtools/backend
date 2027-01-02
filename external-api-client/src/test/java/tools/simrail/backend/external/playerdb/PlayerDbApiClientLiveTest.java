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

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.simrail.backend.external.playerdb.model.PlayerDbResponseWrapper;
import tools.simrail.backend.external.support.LiveApiClientTest;

class PlayerDbApiClientLiveTest extends LiveApiClientTest {

  @Autowired
  private PlayerDbApiClient client;

  @Test
  void steamPlayer() {
    var response = this.client.getSteamPlayer("76561198342066455");
    Assertions.assertThat(response.code()).isEqualTo(PlayerDbResponseWrapper.RESPONSE_CODE_SUCCESS);

    var player = response.data().player();
    Assertions.assertThat(player.id()).isEqualTo("76561198342066455");
    Assertions.assertThat(player.username()).isEqualTo("derklaro");
    Assertions.assertThat(player.avatarUrl()).startsWith("https://avatars.steamstatic.com/").endsWith("_full.jpg");
    Assertions.assertThat(player.metadata().path("loccountrycode").isString()).isTrue();
  }

  @Test
  void xboxPlayer() {
    var response = this.client.getXboxPlayer("2535457121968519");
    Assumptions.assumeFalse(PlayerDbResponseWrapper.RESPONSE_CODE_XBOX_API_RATELIMIT.equals(response.code()));
    Assertions.assertThat(response.code()).isEqualTo(PlayerDbResponseWrapper.RESPONSE_CODE_SUCCESS);

    var player = response.data().player();
    Assertions.assertThat(player.id()).isEqualTo("2535457121968519");
    Assertions.assertThat(player.username()).isEqualTo("derklaro7460");
    Assertions.assertThat(player.avatarUrl())
      .startsWith("https://images-eds-ssl.xboxlive.com/image")
      .endsWith("&format=png&h=180&w=180");
    Assertions.assertThat(player.metadata().path("location").isString()).isTrue();
  }

  @Test
  void invalidSteamId() {
    var response = this.client.getSteamPlayer("76561197960265728");
    Assertions.assertThat(response.code()).isEqualTo(PlayerDbResponseWrapper.RESPONSE_CODE_STEAM_ID_INVALID);
    Assertions.assertThat(response.data()).isNotNull();
    Assertions.assertThat(response.data().player()).isNull();
  }

  @Test
  void invalidXboxId() {
    var response = this.client.getXboxPlayer("2535467890123456");
    Assumptions.assumeFalse(PlayerDbResponseWrapper.RESPONSE_CODE_XBOX_API_RATELIMIT.equals(response.code()));
    Assertions.assertThat(response.code()).isEqualTo(PlayerDbResponseWrapper.RESPONSE_CODE_XBOX_NOT_FOUND);
    Assertions.assertThat(response.data()).isNotNull();
    Assertions.assertThat(response.data().player()).isNull();
  }
}
