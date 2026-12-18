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

package tools.simrail.backend.api.dispatchpost;

import com.jayway.jsonpath.JsonPath;
import java.util.Comparator;
import java.util.UUID;
import java.util.stream.Stream;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.simrail.backend.api.pagination.Cursors;
import tools.simrail.backend.api.support.IntegrationTest;
import tools.simrail.backend.api.support.TestDataFactory;
import tools.simrail.backend.database.generated.jooq.tables.records.DispatchPostRecord;
import tools.simrail.backend.database.generated.jooq.tables.records.ServerRecord;

/**
 * Tests for the dispatch post routes.
 */
class DispatchPostApiIntegrationTest extends IntegrationTest {

  private ServerRecord server;

  private static Object[] idsInDatabaseOrder(DispatchPostRecord... posts) {
    return Stream.of(posts).map(post -> post.getId().toString()).sorted(Comparator.naturalOrder()).toArray();
  }

  @BeforeEach
  void createServer() {
    this.server = this.testData.createServer("de1");
  }

  @Test
  void dispatchPostContainsItsDataAndCurrentDispatcher() {
    var post = this.testData.createDispatchPost(this.server, "Katowice");
    this.testData.setDispatcher(post, "76561198000000001");

    Assertions.assertThat(this.mvc.get().uri("/sit-dispatch-posts/v3/{id}", post.getId()))
      .hasStatusOk()
      .bodyJson()
      .isLenientlyEqualTo("""
        {
          "id": "%s",
          "serverId": "%s",
          "pointId": "%s",
          "name": "Katowice",
          "difficulty": 3,
          "position": {"latitude": 50.2576071, "longitude": 19.0171456},
          "imageUrls": ["https://static.simrail.eu/dispatch-posts/Katowice.jpg"],
          "dispatcher": {"id": "76561198000000001", "platform": "STEAM"},
          "deleted": false,
          "registeredTime": "2026-01-01T10:00:00Z",
          "lastUpdatedTime": "2026-12-01T10:00:00Z"
        }
        """.formatted(post.getId(), this.server.getId(), TestDataFactory.DEFAULT_POINT_ID));
  }

  @Test
  void unoccupiedDispatchPostHasNoDispatcher() {
    var post = this.testData.createDispatchPost(this.server, "Katowice");

    Assertions.assertThat(this.mvc.get().uri("/sit-dispatch-posts/v3/{id}", post.getId()))
      .hasStatusOk()
      .bodyJson()
      .doesNotHavePath("$.dispatcher");
  }

  @Test
  void unknownDispatchPostIsNotFound() {
    Assertions.assertThat(this.mvc.get().uri("/sit-dispatch-posts/v3/{id}", UUID.randomUUID()))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "DISPATCH_POST_NOT_FOUND"}
        """);
  }

  @Test
  void listingCanBeFiltered() {
    var otherServer = this.testData.createServer("pl1");
    var otherPoint = UUID.randomUUID();
    var matching = this.testData.createDispatchPost(this.server, "Matching", otherPoint, 2, false);
    this.testData.createDispatchPost(otherServer, "Other server", otherPoint, 2, false);
    this.testData.createDispatchPost(this.server, "Other point", TestDataFactory.DEFAULT_POINT_ID, 2, false);
    this.testData.createDispatchPost(this.server, "Other difficulty", otherPoint, 4, false);
    this.testData.createDispatchPost(this.server, "Deleted", otherPoint, 2, true);

    var uri = "/sit-dispatch-posts/v3?serverId={serverId}&pointId={pointId}&difficulty=2&deleted=false";
    Assertions.assertThat(this.mvc.get().uri(uri, this.server.getId(), otherPoint))
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$.items[*].id")
      .asArray()
      .containsExactly(matching.getId().toString());
  }

  @Test
  void listingIsPaginatedByCursor() throws Exception {
    var first = this.testData.createDispatchPost(this.server, "First");
    var second = this.testData.createDispatchPost(this.server, "Second");
    var third = this.testData.createDispatchPost(this.server, "Third");
    var orderedIds = idsInDatabaseOrder(first, second, third);

    var firstPage = this.mvc.get().uri("/sit-dispatch-posts/v3?limit=2").exchange();
    Assertions.assertThat(firstPage)
      .hasStatusOk()
      .bodyJson()
      .extractingPath("$.items[*].id")
      .asArray()
      .containsExactly(orderedIds[0], orderedIds[1]);

    String nextCursor = JsonPath.read(firstPage.getResponse().getContentAsString(), "$.nextCursor");
    var secondPage = this.mvc.get().uri("/sit-dispatch-posts/v3?limit=2&cursor={cursor}", nextCursor);
    Assertions.assertThat(secondPage)
      .hasStatusOk()
      .bodyJson()
      .doesNotHavePath("$.nextCursor")
      .extractingPath("$.items[*].id")
      .asArray()
      .containsExactly(orderedIds[2]);
  }

  @Test
  void invalidCursorIsRejected() {
    var cursorWithoutId = Cursors.encode("not-an-id");
    for (var cursor : new String[]{"%%%", cursorWithoutId}) {
      Assertions.assertThat(this.mvc.get().uri("/sit-dispatch-posts/v3?cursor={cursor}", cursor))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .isLenientlyEqualTo("""
          {"code": "INVALID_CURSOR"}
          """);
    }
  }

  @Test
  void invalidFilterIsRejected() {
    Assertions.assertThat(this.mvc.get().uri("/sit-dispatch-posts/v3?difficulty=6"))
      .hasStatus(HttpStatus.BAD_REQUEST)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST", "errors": [{"field": "difficulty"}]}
        """);
  }
}
