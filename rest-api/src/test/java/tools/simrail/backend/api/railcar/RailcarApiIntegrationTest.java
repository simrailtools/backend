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

package tools.simrail.backend.api.railcar;

import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import tools.simrail.backend.api.support.IntegrationTest;

/**
 * Tests for the railcar routes, based on the railcar data bundled with the application.
 */
class RailcarApiIntegrationTest extends IntegrationTest {

  private static final String IMPULS_SIMRAIL_ID = "Impuls/36wed-001";
  private static final String IMPULS_ID = "c45d7200-5d13-4ef6-8ae7-41af95f83880";

  @Test
  void listingReturnsTheWholeCatalog() {
    Assertions.assertThat(this.mvc.get().uri("/sit-railcars/v3"))
      .hasStatusOk()
      .containsHeader(HttpHeaders.ETAG)
      .bodyJson()
      .extractingPath("$[*].id")
      .asArray()
      .hasSizeGreaterThan(100)
      .contains(IMPULS_ID);
  }

  @Test
  void listingIsNotModifiedIfETagMatches() {
    var response = this.mvc.get().uri("/sit-railcars/v3").exchange();
    var etag = response.getResponse().getHeader(HttpHeaders.ETAG);

    Assertions.assertThat(etag).isNotBlank();
    Assertions.assertThat(this.mvc.get().uri("/sit-railcars/v3").header(HttpHeaders.IF_NONE_MATCH, etag))
      .hasStatus(HttpStatus.NOT_MODIFIED)
      .hasHeader(HttpHeaders.ETAG, etag);
  }

  @Test
  void railcarContainsItsData() {
    Assertions.assertThat(this.mvc.get().uri("/sit-railcars/v3/{id}", IMPULS_ID))
      .hasStatusOk()
      .containsHeader(HttpHeaders.ETAG)
      .bodyJson()
      .isLenientlyEqualTo("""
        {
          "id": "%s",
          "displayName": "36WEd 001",
          "type": "ELECTRIC_MULTIPLE_UNIT",
          "simRailId": "%s",
          "requiredDlcId": "4380650",
          "designation": "36WEd",
          "producer": "Newag",
          "productionYears": "2018-2019",
          "weight": 110.0,
          "width": 3.0,
          "length": 59.3,
          "maxSpeed": 160
        }
        """.formatted(IMPULS_ID, IMPULS_SIMRAIL_ID))
      .doesNotHavePath("$.name");
  }

  @Test
  void railcarIsNotModifiedIfETagMatches() {
    var response = this.mvc.get().uri("/sit-railcars/v3/{id}", IMPULS_ID).exchange();
    var etag = response.getResponse().getHeader(HttpHeaders.ETAG);

    Assertions.assertThat(this.mvc.get()
        .uri("/sit-railcars/v3/{id}", IMPULS_ID)
        .header(HttpHeaders.IF_NONE_MATCH, etag))
      .hasStatus(HttpStatus.NOT_MODIFIED);
  }

  @Test
  void railcarCanBeFoundBySimRailId() {
    Assertions.assertThat(this.mvc.get().uri("/sit-railcars/v3/by-simrail-id?simRailId={id}", IMPULS_SIMRAIL_ID))
      .hasStatusOk()
      .bodyJson()
      .isLenientlyEqualTo("""
        {"id": "%s"}
        """.formatted(IMPULS_ID));
  }

  @Test
  void unknownRailcarIsNotFound() {
    Assertions.assertThat(this.mvc.get().uri("/sit-railcars/v3/{id}", UUID.randomUUID()))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "RAILCAR_NOT_FOUND"}
        """);
    Assertions.assertThat(this.mvc.get().uri("/sit-railcars/v3/by-simrail-id?simRailId=Unknown/railcar"))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "RAILCAR_NOT_FOUND"}
        """);
  }

  @Test
  void simRailIdIsRequired() {
    Assertions.assertThat(this.mvc.get().uri("/sit-railcars/v3/by-simrail-id"))
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST", "errors": [{"field": "simRailId"}]}
        """);
  }

  @Test
  void batchReturnsTheKnownRailcars() {
    var request = this.mvc.post()
      .uri("/sit-railcars/v3/batch")
      .contentType(MediaType.APPLICATION_JSON)
      .content("""
        {"ids": ["%s", "%s"]}
        """.formatted(IMPULS_ID, UUID.randomUUID()));
    Assertions.assertThat(request)
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$[*].id")
      .asArray()
      .containsExactly(IMPULS_ID);
  }

  @Test
  void batchWithInvalidIdIsRejected() {
    var request = this.mvc.post()
      .uri("/sit-railcars/v3/batch")
      .contentType(MediaType.APPLICATION_JSON)
      .content("""
        {"ids": ["not-a-uuid"]}
        """);
    Assertions.assertThat(request)
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST"}
        """);
  }
}
