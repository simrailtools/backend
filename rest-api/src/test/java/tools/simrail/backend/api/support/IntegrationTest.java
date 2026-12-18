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

package tools.simrail.backend.api.support;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.wiremock.spring.ConfigureWireMock;
import org.wiremock.spring.EnableWireMock;
import tools.simrail.backend.database.partition.PartitionManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"common", "test"})
@Import({
  TestDataFactory.class,
  JourneyTestDataFactory.class,
  TestContainerConfiguration.class,
})
@EnableWireMock({
  @ConfigureWireMock(name = IntegrationTest.BROUTER_MOCK, baseUrlProperties = "sit.brouter.url"),
  @ConfigureWireMock(name = IntegrationTest.PLAYER_DB_MOCK, baseUrlProperties = "spring.http.serviceclient.playerdb.base-url"),
})
public abstract class IntegrationTest {

  public static final String PLAYER_DB_MOCK = "playerdb";
  public static final String BROUTER_MOCK = "brouter";

  private static final int PARTITION_DAYS_PAST = 14;
  private static final int PARTITION_DAYS_FUTURE = 3;

  private static final String TRUNCATE_STATEMENT = """
    TRUNCATE server,
      dispatch_post,
      journey,
      journey_transport,
      journey_event,
      journey_event_actual,
      journey_vehicle_sequence
    CASCADE
    """;

  @Autowired
  protected MockMvcTester mvc;
  @Autowired
  protected DSLContext dsl;
  @Autowired
  protected TestDataFactory testData;

  @Autowired
  private CacheManager cacheManager;
  @Autowired
  private PartitionManager partitionManager;

  @BeforeEach
  void resetState() {
    this.dsl.execute(TRUNCATE_STATEMENT);
    var today = LocalDate.now(ZoneOffset.UTC);
    this.partitionManager.createPartitions(today.minusDays(PARTITION_DAYS_PAST), today.plusDays(PARTITION_DAYS_FUTURE));
    for (var cacheName : this.cacheManager.getCacheNames()) {
      Objects.requireNonNull(this.cacheManager.getCache(cacheName)).clear();
    }
    this.testData.resetLiveData();
  }
}
