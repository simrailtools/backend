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

package tools.simrail.backend.external.srpanel;

import com.github.tomakehurst.wiremock.client.WireMock;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import tools.simrail.backend.external.srpanel.model.SimRailPanelDispatchPost;
import tools.simrail.backend.external.srpanel.model.SimRailPanelServer;
import tools.simrail.backend.external.srpanel.model.SimRailPanelUserInfo;
import tools.simrail.backend.external.support.ExternalApiClientTest;

class SimRailPanelApiClientTest extends ExternalApiClientTest {

  private static final String ETAG = "W/\"6ed4-xrOlW7pvOWg292lY0opBRb9UVLY\"";

  @Autowired
  private SimRailPanelApiClient client;

  @Test
  void serversAreDecoded() {
    this.upstream.stubFor(WireMock.get("/servers-open")
      .willReturn(WireMock.okJson(fixture("srpanel/servers-open.json"))));

    var response = this.client.getServers();
    Assertions.assertThat(response.success()).isTrue();
    Assertions.assertThat(response.entryCount()).isEqualTo(25);
    Assertions.assertThat(response.entries()).hasSize(25);
    Assertions.assertThat(response.entries().getFirst()).isEqualTo(new SimRailPanelServer(
      "638fe94cd089346098624eb3",
      "cz1",
      "CZ1 (Česky)",
      SimRailPanelServer.Region.EUROPE,
      true));
    Assertions.assertThat(response.entries())
      .filteredOn(server -> server.code().equals("int3"))
      .singleElement()
      .extracting(SimRailPanelServer::region)
      .isEqualTo(SimRailPanelServer.Region.US_NORTH);
    Assertions.assertThat(response.entries())
      .filteredOn(server -> server.code().equals("xbx3-off"))
      .singleElement()
      .extracting(SimRailPanelServer::online)
      .isEqualTo(false);
  }

  @Test
  void trainsAreDecodedWithEtag() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/trains-open"))
      .withQueryParam("serverCode", WireMock.equalTo("de1"))
      .willReturn(WireMock.okJson(fixture("srpanel/trains-open.json")).withHeader("ETag", ETAG)));

    var response = this.client.getTrains("de1", null);
    Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    Assertions.assertThat(response.getHeaders().getETag()).isEqualTo(ETAG);

    var trains = response.getBody().entries();
    Assertions.assertThat(trains).hasSize(2);

    var train = trains.getFirst();
    Assertions.assertThat(train.id()).isEqualTo("6af182e742759f03b7453054");
    Assertions.assertThat(train.runId()).isEqualTo(UUID.fromString("7567ce2f-87d6-499c-bf55-67d68c4cd0ec"));
    Assertions.assertThat(train.number()).isEqualTo("1309");
    Assertions.assertThat(train.name()).isEqualTo("EIJ - EIP");
    Assertions.assertThat(train.serverCode()).isEqualTo("de1");
    Assertions.assertThat(train.vehicles()).containsExactly("Pendolino/ED250-018 Variant");
    Assertions.assertThat(train.departureStationName()).isEqualTo("Warszawa Grochów");
    Assertions.assertThat(train.destinationStationName()).isEqualTo("Kraków Płaszów");
    Assertions.assertThat(train.detailData().driverSteamId()).isNull();
    Assertions.assertThat(train.detailData().currentSpeed()).isEqualTo(200.0);
    Assertions.assertThat(train.detailData().positionLatitude()).isEqualTo(51.95270538330078);
    Assertions.assertThat(train.detailData().nextSignalId()).isEqualTo("Se_R@300,61117,6");
    Assertions.assertThat(train.detailData().nextSignalSpeed()).isEqualTo((short) 32767);
    this.upstream.verify(WireMock.getRequestedFor(WireMock.urlPathEqualTo("/trains-open"))
      .withoutHeader("If-None-Match"));
  }

  @Test
  void notModifiedResponseHasNoBody() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/train-positions-open"))
      .withHeader("If-None-Match", WireMock.equalTo(ETAG))
      .willReturn(WireMock.aResponse().withStatus(304).withHeader("ETag", ETAG)));

    var response = this.client.getTrainPositions("de1", ETAG);
    Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_MODIFIED);
    Assertions.assertThat(response.getHeaders().getETag()).isEqualTo(ETAG);
    Assertions.assertThat(response.getBody()).isNull();
  }

  @Test
  void trainPositionsAreDecoded() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/train-positions-open"))
      .withQueryParam("serverCode", WireMock.equalTo("de1"))
      .willReturn(WireMock.okJson(fixture("srpanel/train-positions-open.json"))));

    var positions = this.client.getTrainPositions("de1", null).getBody().entries();
    Assertions.assertThat(positions).hasSize(2);
    Assertions.assertThat(positions.getLast().id()).isEqualTo("6af182e742759f03b745305d");
    Assertions.assertThat(positions.getLast().currentSpeed()).isEqualTo(62.68202590942383);
    Assertions.assertThat(positions.getLast().positionLatitude()).isEqualTo(50.844051361083984);
    Assertions.assertThat(positions.getLast().positionLongitude()).isEqualTo(19.93981170654297);
  }

  @Test
  void dispatchPostsAreDecoded() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/stations-open"))
      .withQueryParam("serverCode", WireMock.equalTo("de1"))
      .willReturn(WireMock.okJson(fixture("srpanel/stations-open.json"))));

    var posts = this.client.getDispatchPosts("de1", null).getBody().entries();
    Assertions.assertThat(posts).hasSize(5);

    var post = posts.getLast();
    Assertions.assertThat(post.id()).isEqualTo("6408760173983b991bbfcedb");
    Assertions.assertThat(post.stationName()).isEqualTo("Dąbrowa Górnicza");
    Assertions.assertThat(post.stationPrefix()).isEqualTo("DG");
    Assertions.assertThat(post.difficulty()).isEqualTo(1);
    Assertions.assertThat(post.positionLatitude()).isEqualTo(50.32981872558594);
    Assertions.assertThat(post.positionLongitude()).isEqualTo(19.18648910522461);
    Assertions.assertThat(post.image1Url()).isEqualTo("https://api.simrail.eu:8083/Thumbnails/Stations/dg1m.jpg");
    Assertions.assertThat(post.image2Url()).isEqualTo("https://api.simrail.eu:8083/Thumbnails/Stations/dg2.jpg");
    Assertions.assertThat(post.image3Url()).isEqualTo("https://api.simrail.eu:8083/Thumbnails/Stations/dg3.jpg");
    Assertions.assertThat(post.dispatchers())
      .containsExactly(new SimRailPanelDispatchPost.Dispatcher("76561198056123800", null));
    Assertions.assertThat(posts.getFirst().dispatchers()).isEmpty();
  }

  @Test
  void missingPrimitiveValuesAreDecodedAsDefault() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/stations-open")).willReturn(WireMock.okJson("""
      {
        "result": true,
        "data": [{"id": "6408760173983b991bbfcedb", "Name": "Dąbrowa Górnicza", "DifficultyLevel": null, "Unknown": 1}]
      }
      """)));

    var post = this.client.getDispatchPosts("de1", null).getBody().entries().getFirst();
    Assertions.assertThat(post.stationName()).isEqualTo("Dąbrowa Górnicza");
    Assertions.assertThat(post.difficulty()).isZero();
    Assertions.assertThat(post.positionLatitude()).isZero();
  }

  @Test
  void userInfoRequestsAllUsersInPath() {
    this.upstream.stubFor(
      WireMock.get(WireMock.urlPathMatching("/users-open/76561198342066455(,|%2C)76561198056123800"))
        .withQueryParam("force", WireMock.equalTo("true"))
        .willReturn(WireMock.okJson("""
          {
            "result": true,
            "data": [
              {
                "SteamId": "76561198342066455",
                "UserType": "driver",
                "ServerCode": "de1",
                "AdditionalInformation": {"TrainNoLocal": "1309"}
              },
              {"SteamId": "76561198056123800"}
            ]
          }
          """)));

    var users = this.client.getUserInfo(List.of("76561198342066455", "76561198056123800")).entries();
    Assertions.assertThat(users).containsExactly(
      new SimRailPanelUserInfo(
        "76561198342066455",
        SimRailPanelUserInfo.State.DRIVER,
        "de1",
        new SimRailPanelUserInfo.DetailData("1309", null)),
      new SimRailPanelUserInfo("76561198056123800", SimRailPanelUserInfo.State.NONE, null, null));
  }
}
