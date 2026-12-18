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

package tools.simrail.backend.api.server;

import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.simrail.backend.api.support.IntegrationTest;

/**
 * Tests for the server routes.
 */
class ServerApiIntegrationTest extends IntegrationTest {

  @Test
  void listingReturnsServersOrderedByCodeWithoutDeletedServers() {
    this.testData.createServer("pl1");
    this.testData.createServer("de1");
    this.testData.createDeletedServer("en1");

    Assertions.assertThat(this.mvc.get().uri("/sit-servers/v3"))
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$[*].code")
      .asArray()
      .containsExactly("de1", "pl1");
  }

  @Test
  void listingIncludesDeletedServersOnRequest() {
    this.testData.createServer("pl1");
    this.testData.createDeletedServer("en1");

    Assertions.assertThat(this.mvc.get().uri("/sit-servers/v3?includeDeleted=true"))
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$[*].code")
      .asArray()
      .containsExactly("en1", "pl1");
  }

  @Test
  void serverContainsItsDataAndLiveOnlineState() {
    var server = this.testData.createServer("de1");
    this.testData.markServerOnline(server);

    Assertions.assertThat(this.mvc.get().uri("/sit-servers/v3/{id}", server.getId()))
      .hasStatusOk()
      .bodyJson()
      .isLenientlyEqualTo("""
        {
          "id": "%s",
          "code": "de1",
          "region": "EUROPE",
          "utcOffsetHours": 1,
          "scenery": "FULL",
          "tags": [],
          "online": true,
          "deleted": false,
          "registeredTime": "2026-01-01T10:00:00Z",
          "lastUpdatedTime": "2026-12-01T10:00:00Z"
        }
        """.formatted(server.getId()));
  }

  @Test
  void serverWithoutLiveDataIsOffline() {
    var server = this.testData.createServer("de1");

    Assertions.assertThat(this.mvc.get().uri("/sit-servers/v3/{id}", server.getId()))
      .hasStatusOk()
      .bodyJson()
      .isLenientlyEqualTo("""
        {"online": false}
        """);
  }

  @Test
  void serverCanBeFoundByCode() {
    var server = this.testData.createServer("de1");
    this.testData.createServer("pl1");

    Assertions.assertThat(this.mvc.get().uri("/sit-servers/v3/by-code/de1"))
      .hasStatusOk()
      .bodyJson()
      .isLenientlyEqualTo("""
        {"id": "%s", "code": "de1"}
        """.formatted(server.getId()));
  }

  @Test
  void unknownServerIsNotFound() {
    Assertions.assertThat(this.mvc.get().uri("/sit-servers/v3/{id}", UUID.randomUUID()))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"status": 404, "code": "SERVER_NOT_FOUND"}
        """);
    Assertions.assertThat(this.mvc.get().uri("/sit-servers/v3/by-code/xx1"))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "SERVER_NOT_FOUND"}
        """);
  }

  @Test
  void invalidServerIdIsRejected() {
    Assertions.assertThat(this.mvc.get().uri("/sit-servers/v3/not-a-uuid"))
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"status": 400, "code": "INVALID_REQUEST", "errors": [{"field": "id"}]}
        """);
  }

  @Test
  void invalidServerCodeIsRejected() {
    Assertions.assertThat(this.mvc.get().uri("/sit-servers/v3/by-code/DE1"))
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST", "errors": [{"field": "code"}]}
        """);
  }
}
