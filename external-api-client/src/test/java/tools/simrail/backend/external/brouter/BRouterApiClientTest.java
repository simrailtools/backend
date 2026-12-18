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

package tools.simrail.backend.external.brouter;

import com.github.tomakehurst.wiremock.client.WireMock;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.simrail.backend.external.brouter.request.BRouterRouteRequest;
import tools.simrail.backend.external.support.ExternalApiClientTest;

class BRouterApiClientTest extends ExternalApiClientTest {

  @Autowired
  private BRouterApiClient client;

  @Test
  void routeRequestIsSentAsQueryParameters() {
    this.upstream.stubFor(WireMock.get(WireMock.urlPathEqualTo("/brouter"))
      .withQueryParam("lonlats", WireMock.equalTo("19.4231231,50.481008999348|19.467981,50.5844056993271"))
      .withQueryParam("profile", WireMock.equalTo("rail"))
      .withQueryParam("alternativeidx", WireMock.equalTo("1"))
      .withQueryParam("format", WireMock.equalTo("geojson"))
      .willReturn(WireMock.okJson("{\"type\": \"FeatureCollection\", \"features\": []}")));
    var request = new BRouterRouteRequest(
      List.of(
        new BRouterRouteRequest.GeoPosition(50.481008999348, 19.4231231),
        new BRouterRouteRequest.GeoPosition(50.5844056993271, 19.467981)),
      "rail",
      BRouterRouteRequest.AlternativeMode.FIRST_ALTERNATIVE,
      BRouterRouteRequest.OutputFormat.GEOJSON);

    var route = this.client.route(request);
    Assertions.assertThat(route).isEqualTo("{\"type\": \"FeatureCollection\", \"features\": []}");
  }
}
