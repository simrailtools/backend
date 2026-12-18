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

package tools.simrail.backend.collector.server;

import com.github.tomakehurst.wiremock.client.WireMock;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import tools.simrail.backend.collector.support.CollectorIntegrationTest;
import tools.simrail.backend.common.server.SimRailServerRegion;
import tools.simrail.backend.common.server.SimRailServerScenery;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.generated.jooq.tables.records.ServerRecord;

class ServerCollectionTaskIntegrationTest extends CollectorIntegrationTest {

  // the server time is exactly one hour ahead of the response date
  private static final String RESPONSE_DATE = "Fri, 18 Dec 2026 20:45:04 GMT";
  private static final String SERVER_TIME_MILLIS = "1797630304000";

  @Autowired
  private ServerCollectionTask collectionTask;

  private static String serversResponse(String... serverCodes) throws IOException {
    var codes = List.of(serverCodes);
    var fixture = new ClassPathResource("fixtures/server/servers-open.json").getContentAsByteArray();
    var response = (ObjectNode) new JsonMapper().readTree(fixture);
    var servers = response.withArray("data");
    for (var index = servers.size() - 1; index >= 0; index--) {
      if (!codes.contains(servers.get(index).path("ServerCode").asString())) {
        servers.remove(index);
      }
    }
    return response.put("count", servers.size()).toString();
  }

  @BeforeEach
  void stubServerTime() {
    this.simrailMock.stubFor(WireMock.get(WireMock.urlPathEqualTo("/api/getTime"))
      .willReturn(WireMock.okJson(SERVER_TIME_MILLIS).withHeader("Date", RESPONSE_DATE)));
  }

  @Test
  void collectedServersAreStored() throws Exception {
    this.simrailMock.stubFor(WireMock.get("/servers-open")
      .willReturn(WireMock.okJson(serversResponse("de1", "int3", "pl1", "xbx1"))));
    this.collectionTask.collectServerInformation();

    var servers = this.dsl.selectFrom(Tables.SERVER).orderBy(Tables.SERVER.CODE).fetch();
    Assertions.assertThat(servers).extracting(ServerRecord::getCode).containsExactly("de1", "int3", "pl1", "xbx1");
    Assertions.assertThat(servers).allSatisfy(server -> {
      Assertions.assertThat(server.getUtcOffsetHours()).isEqualTo(1);
      Assertions.assertThat(server.getDeleted()).isFalse();
    });

    var de1 = servers.getFirst();
    Assertions.assertThat(de1.getForeignId()).isEqualTo("638fc4ddb8d1724f7a1ce319");
    Assertions.assertThat(de1.getRegion()).isEqualTo(SimRailServerRegion.EUROPE);
    Assertions.assertThat(de1.getLanguage()).isEqualTo("Deutsch");
    Assertions.assertThat(de1.getTags()).containsExactly("KEINE EVENTS");
    Assertions.assertThat(de1.getScenery()).isEqualTo(SimRailServerScenery.WARSAW_LODZ_KRAKOW_KATOWICE);
    Assertions.assertThat(de1.getRegisteredSince()).isEqualTo(Instant.parse("2022-12-06T22:40:29Z"));

    var int3 = servers.get(1);
    Assertions.assertThat(int3.getRegion()).isEqualTo(SimRailServerRegion.US_NORTH);
    Assertions.assertThat(int3.getLanguage()).isNull();
    Assertions.assertThat(int3.getTags()).isEmpty();
    Assertions.assertThat(int3.getScenery()).isEqualTo(SimRailServerScenery.WARSAW_LODZ_KRAKOW_KATOWICE);

    var pl1 = servers.get(2);
    Assertions.assertThat(pl1.getLanguage()).isEqualTo("Polski");
    Assertions.assertThat(pl1.getTags()).containsExactly("Dla zaawansowanych");

    var xbx1 = servers.get(3);
    Assertions.assertThat(xbx1.getLanguage()).isEqualTo("Polski");
    Assertions.assertThat(xbx1.getTags()).isEmpty();
    Assertions.assertThat(xbx1.getScenery()).isEqualTo(SimRailServerScenery.WARSAW_KATOWICE_KRAKOW);

    Assertions.assertThat(this.collectionTask.getServers())
      .extracting(SimRailServerDescriptor::code)
      .containsExactly("de1", "int3", "pl1", "xbx1");
    Assertions.assertThat(this.collectionTask.findServerByCode("de1")).get().satisfies(descriptor -> {
      Assertions.assertThat(descriptor.id()).isEqualTo(de1.getId());
      Assertions.assertThat(descriptor.foreignId()).isEqualTo("638fc4ddb8d1724f7a1ce319");
      Assertions.assertThat(descriptor.serverTimeUtcOffsetSeconds()).isEqualTo(3600);
    });
  }

  @Test
  void unchangedServersAreNotWrittenAgain() throws Exception {
    this.simrailMock.stubFor(WireMock.get("/servers-open")
      .willReturn(WireMock.okJson(serversResponse("de1", "pl1"))));
    this.collectionTask.collectServerInformation();

    var firstUpdateTimes = this.dsl.select(Tables.SERVER.CODE, Tables.SERVER.UPDATED_AT)
      .from(Tables.SERVER)
      .fetchMap(Tables.SERVER.CODE, Tables.SERVER.UPDATED_AT);
    this.collectionTask.collectServerInformation();

    var secondUpdateTimes = this.dsl.select(Tables.SERVER.CODE, Tables.SERVER.UPDATED_AT)
      .from(Tables.SERVER)
      .fetchMap(Tables.SERVER.CODE, Tables.SERVER.UPDATED_AT);
    Assertions.assertThat(secondUpdateTimes).hasSize(2).isEqualTo(firstUpdateTimes);
  }

  @Test
  void vanishedServerIsMarkedAsDeleted() throws Exception {
    this.simrailMock.stubFor(WireMock.get("/servers-open")
      .willReturn(WireMock.okJson(serversResponse("de1", "pl1"))));
    this.collectionTask.collectServerInformation();

    this.simrailMock.stubFor(WireMock.get("/servers-open")
      .willReturn(WireMock.okJson(serversResponse("de1"))));
    this.collectionTask.collectServerInformation();

    var deletedByCode = this.dsl.select(Tables.SERVER.CODE, Tables.SERVER.DELETED)
      .from(Tables.SERVER)
      .fetchMap(Tables.SERVER.CODE, Tables.SERVER.DELETED);
    Assertions.assertThat(deletedByCode).containsExactlyInAnyOrderEntriesOf(Map.of("de1", false, "pl1", true));
    Assertions.assertThat(this.collectionTask.getServers())
      .extracting(SimRailServerDescriptor::code)
      .containsExactly("de1");
  }

  @Test
  void returningServerIsRestored() throws Exception {
    this.simrailMock.stubFor(WireMock.get("/servers-open")
      .willReturn(WireMock.okJson(serversResponse("de1", "pl1"))));
    this.collectionTask.collectServerInformation();

    this.simrailMock.stubFor(WireMock.get("/servers-open")
      .willReturn(WireMock.okJson(serversResponse("de1"))));
    this.collectionTask.collectServerInformation();

    this.simrailMock.stubFor(WireMock.get("/servers-open")
      .willReturn(WireMock.okJson(serversResponse("de1", "pl1"))));
    this.collectionTask.collectServerInformation();

    var deleted = this.dsl.select(Tables.SERVER.DELETED).from(Tables.SERVER).fetch(Tables.SERVER.DELETED);
    Assertions.assertThat(deleted).containsExactly(false, false);
  }
}
