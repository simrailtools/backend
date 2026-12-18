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

package tools.simrail.backend.collector.support;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.nats.client.Connection;
import io.nats.client.Nats;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.wiremock.spring.ConfigureWireMock;
import org.wiremock.spring.EnableWireMock;
import org.wiremock.spring.InjectWireMock;
import tools.simrail.backend.collector.server.SimRailServerDescriptor;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.proto.EventBusProto;
import tools.simrail.backend.common.server.SimRailServerRegion;
import tools.simrail.backend.common.server.SimRailServerScenery;
import tools.simrail.backend.database.generated.jooq.Tables;

@SpringBootTest
@ActiveProfiles({"common", "test"})
@Import(TestContainerConfiguration.class)
@EnableWireMock(@ConfigureWireMock(
  name = CollectorIntegrationTest.SIMRAIL_MOCK,
  baseUrlProperties = {
    "spring.http.serviceclient.simrail-aws.base-url",
    "spring.http.serviceclient.simrail-panel.base-url",
  }))
public abstract class CollectorIntegrationTest {

  public static final String SIMRAIL_MOCK = "simrail";
  private static final String TRUNCATE_STATEMENT = """
    TRUNCATE journey_event_actual,
      journey_event,
      journey_transport,
      journey_vehicle_sequence,
      journey, dispatch_post,
      server
    CASCADE
    """;

  @Autowired
  protected DSLContext dsl;
  @InjectWireMock(SIMRAIL_MOCK)
  protected WireMockServer simrailMock;

  @Value("${sit.nats.url}")
  private String natsUrl;
  @Autowired
  @Qualifier("journey_realtime_cache")
  private DataCache<EventBusProto.JourneyUpdateFrame> journeyCache;

  @BeforeEach
  void resetState() {
    this.dsl.execute(TRUNCATE_STATEMENT);
    for (var frame : this.journeyCache.cachedValuesSnapshot()) {
      this.journeyCache.removeByPrimaryKey(frame.getIds().getDataId());
    }
  }

  protected SimRailServerDescriptor createServer() {
    var id = UUID.randomUUID();
    var foreignIdBytes = new byte[12];
    ThreadLocalRandom.current().nextBytes(foreignIdBytes);
    var foreignId = HexFormat.of().formatHex(foreignIdBytes);
    var code = "test" + ThreadLocalRandom.current().nextInt(1_000_000);
    this.dsl.insertInto(Tables.SERVER)
      .set(Tables.SERVER.ID, id)
      .set(Tables.SERVER.FOREIGN_ID, foreignId)
      .set(Tables.SERVER.CODE, code)
      .set(Tables.SERVER.REGION, SimRailServerRegion.EUROPE)
      .set(Tables.SERVER.UTC_OFFSET_HOURS, 0)
      .set(Tables.SERVER.SCENERY, SimRailServerScenery.FULL)
      .set(Tables.SERVER.TAGS, List.of())
      .set(Tables.SERVER.DELETED, false)
      .set(Tables.SERVER.REGISTERED_SINCE, Instant.now())
      .set(Tables.SERVER.UPDATED_AT, Instant.now())
      .execute();
    return new SimRailServerDescriptor(id, foreignId, code, 0);
  }

  protected Connection openEventBusConnection() throws Exception {
    return Nats.connect(this.natsUrl);
  }
}
