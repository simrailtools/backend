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

package tools.simrail.backend.api.point;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import tools.simrail.backend.api.support.IntegrationTest;

/**
 * Tests for the point routes, based on the point data bundled with the application.
 */
class PointApiIntegrationTest extends IntegrationTest {

  private static final String KATOWICE_ID = "9474d33a-1f42-4e1e-8bf8-84258e4e3dfa";
  private static final String KRAKOW_GLOWNY_ID = "44af7a07-1f5b-4700-b140-576d9d48e0ef";
  private static final String WARSZAWA_CENTRALNA_ID = "889e2e4c-c306-47ca-8fd6-31e145090be3";

  @Test
  void pointContainsItsDataAndPlatforms() {
    Assertions.assertThat(this.mvc.get().uri("/sit-points/v3/{id}", KATOWICE_ID))
      .hasStatusOk()
      .containsHeader(HttpHeaders.ETAG)
      .bodyJson()
      .isLenientlyEqualTo("""
        {
          "id": "%s",
          "name": "Katowice",
          "country": "POL",
          "position": {"latitude": 50.2576071, "longitude": 19.0171456},
          "stopPlace": false
        }
        """.formatted(KATOWICE_ID))
      .extractingPath("$.platforms")
      .asArray()
      .isNotEmpty();
  }

  @Test
  void pointIsNotModifiedIfETagMatches() {
    var response = this.mvc.get().uri("/sit-points/v3/{id}", KATOWICE_ID).exchange();
    var etag = response.getResponse().getHeader(HttpHeaders.ETAG);

    Assertions.assertThat(etag).isNotBlank();
    Assertions.assertThat(this.mvc.get()
        .uri("/sit-points/v3/{id}", KATOWICE_ID)
        .header(HttpHeaders.IF_NONE_MATCH, etag))
      .hasStatus(HttpStatus.NOT_MODIFIED)
      .hasHeader(HttpHeaders.ETAG, etag);
  }

  @Test
  void unknownPointIsNotFound() {
    Assertions.assertThat(this.mvc.get().uri("/sit-points/v3/{id}", UUID.randomUUID()))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "POINT_NOT_FOUND"}
        """);
  }

  @Test
  void listingIsPaginatedByCursor() throws Exception {
    var allIds = this.listPointIds("/sit-points/v3?limit=6");
    var firstPage = this.mvc.get().uri("/sit-points/v3?limit=3").exchange();
    String nextCursor = JsonPath.read(firstPage.getResponse().getContentAsString(), "$.nextCursor");
    var secondPageIds = this.listPointIds("/sit-points/v3?limit=3&cursor=" + nextCursor);

    Assertions.assertThat(allIds).hasSize(6);
    Assertions.assertThat(firstPage)
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$.items[*].id")
      .asArray()
      .containsExactlyElementsOf(allIds.subList(0, 3));
    Assertions.assertThat(secondPageIds).containsExactlyElementsOf(allIds.subList(3, 6));
  }

  @Test
  void listingCanBeFilteredByCountry() {
    Assertions.assertThat(this.mvc.get().uri("/sit-points/v3?countries=AUT&countries=DEU&limit=100"))
      .hasStatusOk()
      .bodyJson()
      .doesNotHavePath("$.nextCursor")
      .extractingPath("$.items[*].country")
      .asArray()
      .hasSize(8)
      .containsOnly("AUT", "DEU");
  }

  @Test
  void listingIsNotModifiedIfETagMatches() {
    var response = this.mvc.get().uri("/sit-points/v3").exchange();
    var etag = response.getResponse().getHeader(HttpHeaders.ETAG);

    Assertions.assertThat(etag).isNotBlank();
    Assertions.assertThat(this.mvc.get().uri("/sit-points/v3").header(HttpHeaders.IF_NONE_MATCH, etag))
      .hasStatus(HttpStatus.NOT_MODIFIED);
  }

  @Test
  void invalidCountryIsRejected() {
    Assertions.assertThat(this.mvc.get().uri("/sit-points/v3?countries=pol"))
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST", "errors": [{"field": "countries"}]}
        """);
  }

  @Test
  void batchReturnsTheKnownPoints() {
    var request = this.mvc.post()
      .uri("/sit-points/v3/batch")
      .contentType(MediaType.APPLICATION_JSON)
      .content("""
        {"ids": ["%s", "%s", "%s"]}
        """.formatted(KATOWICE_ID, WARSZAWA_CENTRALNA_ID, UUID.randomUUID()));
    Assertions.assertThat(request)
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$[*].id")
      .asArray()
      .containsExactlyInAnyOrder(KATOWICE_ID, WARSZAWA_CENTRALNA_ID);
  }

  @Test
  void emptyBatchIsRejected() {
    var request = this.mvc.post()
      .uri("/sit-points/v3/batch")
      .contentType(MediaType.APPLICATION_JSON)
      .content("""
        {"ids": []}
        """);
    Assertions.assertThat(request)
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST", "errors": [{"field": "ids"}]}
        """);
  }

  @Test
  void searchReturnsExactMatchFirst() {
    Assertions.assertThat(this.mvc.get().uri("/sit-points/v3/search?query=Katowice"))
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$[0].id")
      .isEqualTo(KATOWICE_ID);
  }

  @Test
  void searchIgnoresCaseAndDiacritics() {
    Assertions.assertThat(this.mvc.get().uri("/sit-points/v3/search?query={query}&limit=1", "krakow glowny"))
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$[*].id")
      .asArray()
      .containsExactly(KRAKOW_GLOWNY_ID);
  }

  @Test
  void searchRequiresAQueryOfAtLeastTwoCharacters() {
    Assertions.assertThat(this.mvc.get().uri("/sit-points/v3/search?query=K"))
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST", "errors": [{"field": "query"}]}
        """);
    Assertions.assertThat(this.mvc.get().uri("/sit-points/v3/search"))
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST", "errors": [{"field": "query"}]}
        """);
  }

  @Test
  void nearbyReturnsTheNearestPointFirst() {
    Assertions.assertThat(this.mvc.get().uri("/sit-points/v3/nearby?lat=50.2576&lon=19.0171&radius=500"))
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$[0].id")
      .isEqualTo(KATOWICE_ID);
  }

  @Test
  void nearbyRejectsInvalidPositions() {
    Assertions.assertThat(this.mvc.get().uri("/sit-points/v3/nearby?lat=91&lon=19.0171"))
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST", "errors": [{"field": "lat"}]}
        """);
  }

  private List<String> listPointIds(String uri) throws Exception {
    var response = this.mvc.get().uri(uri).exchange();
    Assertions.assertThat(response).hasStatusOk();
    return JsonPath.read(response.getResponse().getContentAsString(), "$.items[*].id");
  }
}
