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

package tools.simrail.backend.common.railcar;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Year;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, classes = {
  RailcarProvider.class,
  JacksonAutoConfiguration.class,
})
class RailcarProviderTest {

  private static final int MIN_PRODUCTION_YEAR = 1900;

  @Autowired
  private RailcarProvider railcarProvider;

  @Test
  void testAllRailcarsWereLoaded() {
    Assertions.assertThat(this.railcarProvider.railcars).hasSize(172);
  }

  @Test
  void testAllRailcarIdsAreUnique() {
    Assertions.assertThat(this.railcarProvider.railcars).extracting(Railcar::id).doesNotHaveDuplicates();
  }

  @Test
  void testAllRailcarApiIdsAreUnique() {
    Assertions.assertThat(this.railcarProvider.railcars).extracting(Railcar::apiId).doesNotHaveDuplicates();
  }

  @Test
  void testAllRailcarDisplayNamesAreUnique() {
    Assertions.assertThat(this.railcarProvider.railcars).extracting(Railcar::displayName).doesNotHaveDuplicates();
  }

  @Test
  void testFindRailcarByApiId() {
    var railcar = this.railcarProvider.railcars.getFirst();
    Assertions.assertThat(this.railcarProvider.findRailcarByApiId(railcar.apiId())).hasValue(railcar);
    Assertions.assertThat(this.railcarProvider.findRailcarById(railcar.id())).hasValue(railcar);
  }

  @Test
  void testAllRailcarModelsAreValid() {
    for (var railcar : this.railcarProvider.railcars) {
      Assertions.assertThat(railcar).as(railcar.apiId()).hasNoNullFieldsOrPropertiesExcept("name", "requiredDlcId");
      Assertions.assertThat(railcar.weight()).as(railcar.apiId()).isGreaterThan(10);
      Assertions.assertThat(railcar.length()).as(railcar.apiId()).isGreaterThan(1);
      Assertions.assertThat(railcar.width()).as(railcar.apiId()).isGreaterThan(2);
      Assertions.assertThat(railcar.maximumSpeed()).as(railcar.apiId()).isGreaterThanOrEqualTo(10);
      this.assertValidProductionYears(railcar.productionYears());
    }
  }

  private void assertValidProductionYears(String productionYears) {
    if (!productionYears.contains("-")) {
      Assertions.assertThat(Integer.parseInt(productionYears)).isGreaterThan(MIN_PRODUCTION_YEAR);
      return;
    }

    var parts = productionYears.split("-");
    Assertions.assertThat(parts).hasSize(2);
    var productionStart = Integer.parseInt(parts[0]);
    Assertions.assertThat(productionStart).isGreaterThan(MIN_PRODUCTION_YEAR);
    if (parts[1].equals("Present")) {
      Assertions.assertThat(productionStart).isLessThanOrEqualTo(Year.now().getValue());
    } else {
      Assertions.assertThat(Integer.parseInt(parts[1])).isGreaterThan(productionStart);
    }
  }

  @Test
  @Tag("live")
  void testRailcarsFromTrainListCanBeMapped() throws Exception {
    try (var client = HttpClient.newHttpClient()) {
      var request = HttpRequest.newBuilder()
        .GET()
        .uri(URI.create("https://panel.simrail.eu:8084/trains-open?serverCode=de1"))
        .build();
      var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
      Assertions.assertThat(response.statusCode()).isEqualTo(200);

      var activeTrains = JsonMapper.shared().readTree(response.body()).get("data");
      Assertions.assertThat(activeTrains.isArray()).isTrue();
      for (var activeTrain : activeTrains) {
        for (var trainRailcar : activeTrain.get("Vehicles")) {
          var railcarApiId = trainRailcar.asString().split(":")[0];
          Assertions.assertThat(this.railcarProvider.findRailcarByApiId(railcarApiId)).as(railcarApiId).isPresent();
        }
      }
    }
  }
}
