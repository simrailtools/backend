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

package tools.simrail.backend.common.scenery;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.json.JsonMapper;
import tools.simrail.backend.common.server.SimRailServerScenery;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, classes = {
  JacksonAutoConfiguration.class,
  SimRailServerSceneryProvider.class,
})
class SimRailServerSceneryProviderTest {

  @Autowired
  private JsonMapper jsonMapper;
  @Autowired
  private SimRailServerSceneryProvider sceneryProvider;

  @Test
  void testAllSceneriesWereLoaded() {
    Assertions.assertThat(this.sceneryProvider.sceneryByServerId).hasSize(25);
  }

  @Test
  void testFindSceneryByServerId() {
    var scenery = this.sceneryProvider.findSceneryByServerId("638fe94cd089346098624eb3");
    Assertions.assertThat(scenery).hasValue(SimRailServerScenery.WARSAW_LODZ_KRAKOW_KATOWICE);
  }

  @Test
  @Tag("live")
  void testSceneryExistsForAllServers() throws Exception {
    try (var client = HttpClient.newHttpClient()) {
      var request = HttpRequest.newBuilder()
        .GET()
        .uri(URI.create("https://panel.simrail.eu:8084/servers-open"))
        .build();
      var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
      Assertions.assertThat(response.statusCode()).isEqualTo(200);

      var servers = this.jsonMapper.readTree(response.body()).get("data");
      Assertions.assertThat(servers.isEmpty()).isFalse();

      for (var server : servers) {
        var serverId = server.get("id").asString();
        Assertions.assertThat(this.sceneryProvider.findSceneryByServerId(serverId))
          .as("scenery of %s", serverId)
          .isPresent();
      }
    }
  }
}
