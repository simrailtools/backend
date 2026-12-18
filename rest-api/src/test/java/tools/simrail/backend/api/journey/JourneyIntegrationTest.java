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

package tools.simrail.backend.api.journey;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.simrail.backend.api.server.ServerTimeService;
import tools.simrail.backend.api.support.IntegrationTest;
import tools.simrail.backend.api.support.JourneyTestDataFactory;
import tools.simrail.backend.common.cache.DataCache;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.proto.EventBusProto;
import tools.simrail.backend.database.partition.PartitionManager;

/**
 * Base for the integration tests of journeys and boards. The current server time and BRouter are replaced by mocks,
 * journeys are written directly into the database by the {@link JourneyTestDataFactory}.
 */
public abstract class JourneyIntegrationTest extends IntegrationTest {

  protected static final LocalDateTime SERVER_TIME = JourneyTestDataFactory.at("10:00");

  private final List<UUID> journeysWithLiveData = new ArrayList<>();

  protected UUID serverId;
  protected JourneyTestDataFactory journeys;
  @MockitoBean
  protected ServerTimeService serverTimeService;

  @Autowired
  private CacheManager cacheManager;
  @Autowired
  private PartitionManager partitionManager;
  @Autowired
  @Qualifier("journey_realtime_cache")
  private DataCache<EventBusProto.JourneyUpdateFrame> journeyRealtimeCache;

  private static String plusMinutes(LocalTime time, int minutes) {
    return time.plusMinutes(minutes).toString();
  }

  @BeforeEach
  void prepareJourneyData() {
    this.cacheManager.getCacheNames().stream()
      .map(this.cacheManager::getCache)
      .filter(Objects::nonNull)
      .forEach(Cache::clear);
    this.journeys = new JourneyTestDataFactory(this.dsl, this.partitionManager);
    this.serverId = this.journeys.createServer();
    Mockito.when(this.serverTimeService.findCurrentServerTime(this.serverId)).thenReturn(Optional.of(SERVER_TIME));
  }

  @AfterEach
  void removeLiveData() {
    this.journeysWithLiveData.forEach(id -> this.journeyRealtimeCache.removeLocallyByPrimaryKey(id.toString()));
  }

  protected JourneyTestDataFactory.JourneyBuilder regionalJourney(String departure) {
    var start = LocalTime.parse(departure);
    return this.journeys.journey(this.serverId)
      .event(0, JourneyTestDataFactory.CZESTOCHOWA, JourneyEventType.DEPARTURE, departure, JourneyStopType.PASSENGER)
      .stop(
        100,
        JourneyTestDataFactory.CZESTOCHOWA_RAKOW,
        plusMinutes(start, 4),
        plusMinutes(start, 4),
        JourneyStopType.NONE)
      .stop(
        200,
        JourneyTestDataFactory.PORAJ,
        plusMinutes(start, 10),
        plusMinutes(start, 15),
        JourneyStopType.PASSENGER)
      .event(
        300,
        JourneyTestDataFactory.ZAWIERCIE,
        JourneyEventType.ARRIVAL,
        plusMinutes(start, 40),
        JourneyStopType.PASSENGER);
  }

  protected UUID eventId(UUID journeyId, int eventIndex) {
    return this.journeys.eventId(journeyId, eventIndex);
  }

  protected String withEventIds(UUID journeyId, String json) {
    return this.journeys.withEventIds(journeyId, json);
  }

  /**
   * Marks the given journey as driving by putting live data for it into the journey realtime cache.
   */
  protected void driveJourney(UUID journeyId, int speed) {
    var frame = EventBusProto.JourneyUpdateFrame.newBuilder()
      .setBaseData(EventBusProto.BaseFrameData.newBuilder().setTimestamp(System.currentTimeMillis()))
      .setIds(EventBusProto.IdHolder.newBuilder()
        .setDataId(journeyId.toString())
        .setServerId(this.serverId.toString())
        .setForeignId(journeyId.toString()))
      .setJourneyData(EventBusProto.JourneyData.newBuilder()
        .setSpeed(speed)
        .setPosition(EventBusProto.GeoPosition.newBuilder().setLatitude(50.7).setLongitude(19.2))
        .setDriver(EventBusProto.User.newBuilder()
          .setId("76561198000000000")
          .setPlatform(EventBusProto.UserPlatform.STEAM))
        .setNextSignal(EventBusProto.SignalInfo.newBuilder().setName("L1_123").setDistanceMeters(800)))
      .build();
    this.journeyRealtimeCache.updateLocalValue(frame);
    this.journeysWithLiveData.add(journeyId);
  }
}
