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

import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import tools.simrail.backend.external.support.LiveApiClientTest;

class SimRailPanelApiClientLiveTest extends LiveApiClientTest {

  @Autowired
  private SimRailPanelApiClient client;

  @Test
  void servers() {
    var response = this.client.getServers();

    Assertions.assertThat(response.success()).isTrue();
    Assertions.assertThat(response.entryCount()).isNotNull();
    Assertions.assertThat(response.entries()).isNotEmpty().allSatisfy(server -> {
      Assertions.assertThat(server.id()).isNotNull();
      Assertions.assertThat(server.code()).isNotNull();
      Assertions.assertThat(server.name()).isNotNull();
      Assertions.assertThat(server.region()).isNotNull();
    });
  }

  @Test
  void trains() {
    var response = this.client.getTrains("de1", null);
    Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    Assertions.assertThat(response.getBody().success()).isTrue();
    Assertions.assertThat(response.getBody().entries()).isNotNull().allSatisfy(train -> {
      Assertions.assertThat(train.id()).isNotNull();
      Assertions.assertThat(train.name()).isNotNull();
      Assertions.assertThat(train.number()).isNotNull();
      Assertions.assertThat(train.runId()).isNotNull();
      Assertions.assertThat(train.vehicles()).isNotEmpty();
      Assertions.assertThat(train.departureStationName()).isNotNull();
      Assertions.assertThat(train.destinationStationName()).isNotNull();
      Assertions.assertThat(train.detailData()).isNotNull();
    });
  }

  @Test
  void trainPositionsWithEtag() {
    var response = this.client.getTrainPositions("de1", null);
    Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    Assertions.assertThat(response.getBody().entries())
      .isNotNull()
      .allSatisfy(position -> Assertions.assertThat(position.id()).isNotNull());
  }

  @Test
  void dispatchPosts() {
    var response = this.client.getDispatchPosts("de1", null);
    Assertions.assertThat(response.getBody().success()).isTrue();
    Assertions.assertThat(response.getBody().entries()).isNotEmpty().allSatisfy(post -> {
      Assertions.assertThat(post.id()).isNotNull();
      Assertions.assertThat(post.dispatchers()).isNotNull();
      Assertions.assertThat(post.stationName()).isNotNull();
      Assertions.assertThat(post.stationPrefix()).isNotNull();
      Assertions.assertThat(post.difficulty()).isBetween(0, 5);
      Assertions.assertThat(post.image1Url()).isNotNull();
      Assertions.assertThat(post.image2Url()).isNotNull();
      Assertions.assertThat(post.image3Url()).isNotNull();
      Assertions.assertThat(post.positionLatitude()).isNotZero();
      Assertions.assertThat(post.positionLongitude()).isNotZero();
    });
  }

  @Test
  void userInfo() {
    var response = this.client.getUserInfo(List.of("76561198342066455"));
    Assertions.assertThat(response.success()).isTrue();
    Assertions.assertThat(response.entries()).singleElement().satisfies(user -> {
      Assertions.assertThat(user.steamUserId()).isEqualTo("76561198342066455");
      Assertions.assertThat(user.currentState()).isNotNull();
    });
  }
}
