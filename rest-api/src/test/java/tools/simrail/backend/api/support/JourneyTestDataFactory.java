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

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import org.jooq.DSLContext;
import org.jooq.TableRecord;
import tools.simrail.backend.common.journey.JourneyEventActual;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyIds;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.journey.JourneyTransportType;
import tools.simrail.backend.common.server.SimRailServerRegion;
import tools.simrail.backend.common.server.SimRailServerScenery;
import tools.simrail.backend.common.vehicle.JourneyVehicle;
import tools.simrail.backend.common.vehicle.JourneyVehicleStatus;
import tools.simrail.backend.database.generated.jooq.Tables;
import tools.simrail.backend.database.partition.PartitionManager;

/**
 * Writes journeys (plan events, actuals, transports and vehicle sequences) directly into the database, bypassing the
 * collector. Scheduled times are given as time of {@link #GAME_DAY}, the real creation day is today (UTC) so that the
 * partitions of today are used.
 */
public final class JourneyTestDataFactory {

  public static final LocalDate GAME_DAY = LocalDate.of(2026, 12, 18);

  public static final UUID PORAJ = UUID.fromString("ed01bc62-66fd-4b6b-8b14-43285d0df5ca");
  public static final UUID MYSZKOW = UUID.fromString("20221233-1a4c-433e-a220-8c2a5fedfbfa");
  public static final UUID ZAWIERCIE = UUID.fromString("6840caa1-ef46-4cc4-93fb-0f26abf7c7d9");
  public static final UUID CZESTOCHOWA = UUID.fromString("e3e67982-9b50-492e-8738-45670ea59346");
  public static final UUID ZARKI_LETNISKO = UUID.fromString("f927bb8f-6830-4500-804b-de58ce2e0b25");
  public static final UUID CZESTOCHOWA_RAKOW = UUID.fromString("a80b76ca-581a-44d4-87dc-e424fe3ebd09");

  private static final Pattern EVENT_INDEX_PATTERN = Pattern.compile("\"(index|eventIndex)\":\\s*(\\d+)");

  private final DSLContext dsl;
  private final PartitionManager partitionManager;
  private final Map<UUID, List<JourneyPlanEvent>> eventsByJourneyId = new HashMap<>();

  public JourneyTestDataFactory(DSLContext dsl, PartitionManager partitionManager) {
    this.dsl = dsl;
    this.partitionManager = partitionManager;
  }

  public static LocalDateTime at(String time) {
    return GAME_DAY.atTime(LocalTime.parse(time));
  }

  public UUID createServer() {
    var id = UUID.randomUUID();
    var foreignId = UUID.randomUUID().toString().replace("-", "").substring(0, 24);
    this.dsl.newRecord(Tables.SERVER)
      .setId(id)
      .setForeignId(foreignId)
      .setCode("t" + ThreadLocalRandom.current().nextInt(100_000, 999_999))
      .setRegion(SimRailServerRegion.EUROPE)
      .setUtcOffsetHours(1)
      .setScenery(SimRailServerScenery.FULL)
      .setTags(List.of())
      .setDeleted(false)
      .setRegisteredSince(Instant.parse("2024-01-01T00:00:00Z"))
      .setUpdatedAt(Instant.now())
      .insert();
    return id;
  }

  public JourneyBuilder journey(UUID serverId) {
    return new JourneyBuilder(serverId);
  }

  public UUID eventId(UUID journeyId, int eventIndex) {
    return this.eventsByJourneyId.get(journeyId).stream()
      .filter(event -> event.eventIndex() == eventIndex)
      .map(event -> JourneyIds.eventId(journeyId, event))
      .findFirst()
      .orElseThrow(() -> new IllegalArgumentException("No event " + eventIndex + " in journey " + journeyId));
  }

  public String withEventIds(UUID journeyId, String json) {
    return EVENT_INDEX_PATTERN.matcher(json).replaceAll(match -> {
      var key = match.group(1).equals("index") ? "id" : "eventId";
      var eventId = this.eventId(journeyId, Integer.parseInt(match.group(2)));
      return "\"" + key + "\": \"" + eventId + "\"";
    });
  }

  public final class JourneyBuilder {

    private final UUID serverId;
    private final List<JourneyPlanEvent> events = new ArrayList<>();
    private final List<JourneyEventActual> actuals = new ArrayList<>();
    private final List<Integer> eventsOutsidePlayableArea = new ArrayList<>();

    private String line;
    private String category = "ROJ";
    private String number = "14100";
    private JourneyTransportType type = JourneyTransportType.REGIONAL_TRAIN;

    private Instant firstSeenTime;
    private Instant lastSeenTime;
    private boolean cancelled;
    private Instant updatedAt = Instant.parse("2026-12-18T09:00:00Z");

    private JourneyVehicleStatus vehicleStatus;
    private List<JourneyVehicle> vehicles = List.of();

    private JourneyBuilder(UUID serverId) {
      this.serverId = serverId;
    }

    public JourneyBuilder transport(String category, String number, JourneyTransportType type) {
      this.category = category;
      this.number = number;
      this.type = type;
      return this;
    }

    public JourneyBuilder line(String line) {
      this.line = line;
      return this;
    }

    public JourneyBuilder event(
      int index,
      UUID pointId,
      JourneyEventType eventType,
      String time,
      JourneyStopType stop
    ) {
      var track = stop == JourneyStopType.PASSENGER ? 1 : null;
      this.events.add(new JourneyPlanEvent(
        index,
        pointId,
        eventType,
        at(time),
        stop,
        track,
        track,
        0,
        120,
        true,
        false,
        false));
      return this;
    }

    public JourneyBuilder stop(int arrivalIndex, UUID pointId, String arrival, String departure, JourneyStopType stop) {
      return this
        .event(arrivalIndex, pointId, JourneyEventType.ARRIVAL, arrival, stop)
        .event(arrivalIndex + 1, pointId, JourneyEventType.DEPARTURE, departure, stop);
    }

    public JourneyBuilder additionalStop(int arrivalIndex, UUID pointId, String time) {
      for (var eventType : List.of(JourneyEventType.ARRIVAL, JourneyEventType.DEPARTURE)) {
        var index = eventType == JourneyEventType.ARRIVAL ? arrivalIndex : arrivalIndex + 1;
        this.events.add(new JourneyPlanEvent(
          index,
          pointId,
          eventType,
          at(time),
          JourneyStopType.NONE,
          null,
          null,
          0,
          120,
          true,
          false,
          true));
      }
      return this;
    }

    public JourneyBuilder outsidePlayableArea(Integer... eventIndexes) {
      this.eventsOutsidePlayableArea.addAll(Arrays.asList(eventIndexes));
      return this;
    }

    public JourneyBuilder actual(int eventIndex, String time) {
      this.actuals.add(new JourneyEventActual(eventIndex, at(time), null, null));
      return this;
    }

    public JourneyBuilder actual(int eventIndex, String time, int track, int platform) {
      this.actuals.add(new JourneyEventActual(eventIndex, at(time), track, platform));
      return this;
    }

    public JourneyBuilder firstSeen(Instant firstSeenTime) {
      this.firstSeenTime = firstSeenTime;
      return this;
    }

    public JourneyBuilder removed(Instant lastSeenTime) {
      this.lastSeenTime = lastSeenTime;
      return this;
    }

    public JourneyBuilder cancelled() {
      this.cancelled = true;
      return this;
    }

    public JourneyBuilder updatedAt(Instant updatedAt) {
      this.updatedAt = updatedAt;
      return this;
    }

    public JourneyBuilder vehicles(JourneyVehicleStatus status, JourneyVehicle... vehicles) {
      this.vehicleStatus = status;
      this.vehicles = List.of(vehicles);
      return this;
    }

    public UUID insert() {
      var journeyId = UUID.randomUUID();
      var createdDay = LocalDate.now(ZoneOffset.UTC);
      JourneyTestDataFactory.this.partitionManager.createPartitions(createdDay, createdDay);
      JourneyTestDataFactory.this.eventsByJourneyId.put(journeyId, List.copyOf(this.events));

      var plan = this.playableEvents();
      var firstEventTime = plan.getFirst().scheduledTime();
      var lastEventTime = plan.getLast().scheduledTime();
      var firstPlayableTime = plan.stream()
        .filter(JourneyPlanEvent::inPlayableBorder)
        .map(JourneyPlanEvent::scheduledTime)
        .findFirst()
        .orElse(null);

      var dsl = JourneyTestDataFactory.this.dsl;
      var records = new ArrayList<TableRecord<?>>();
      records.add(dsl.newRecord(Tables.JOURNEY)
        .setId(journeyId)
        .setServerId(this.serverId)
        .setForeignRunId(UUID.randomUUID())
        .setCreatedDay(createdDay)
        .setFirstEventTime(firstEventTime)
        .setLastEventTime(lastEventTime)
        .setFirstPlayableTime(firstPlayableTime)
        .setTimetableHash(0L)
        .setFirstSeenTime(this.firstSeenTime)
        .setLastSeenTime(this.lastSeenTime)
        .setCancelled(this.cancelled)
        .setUpdatedAt(this.updatedAt));
      records.add(dsl.newRecord(Tables.JOURNEY_TRANSPORT)
        .setJourneyId(journeyId)
        .setSegmentIndex(0)
        .setCreatedDay(createdDay)
        .setServerId(this.serverId)
        .setCategory(this.category)
        .setNumber(this.number)
        .setType(this.type)
        .setLine(this.line)
        .setFirstEventTime(firstEventTime)
        .setLastEventTime(lastEventTime));
      for (var event : plan) {
        records.add(dsl.newRecord(Tables.JOURNEY_EVENT)
          .setJourneyId(journeyId)
          .setEventIndex(event.eventIndex())
          .setCreatedDay(createdDay)
          .setServerId(this.serverId)
          .setPointId(event.pointId())
          .setEventType(event.eventType())
          .setScheduledTime(event.scheduledTime())
          .setStopType(event.stopType())
          .setScheduledTrack(event.scheduledTrack())
          .setScheduledPlatform(event.scheduledPlatform())
          .setSegmentIndex(event.segmentIndex())
          .setMaxSpeed(event.maxSpeed())
          .setInPlayableBorder(event.inPlayableBorder())
          .setEntersPlayable(event.entersPlayable())
          .setAdditional(event.additional()));
      }

      for (var actual : this.actuals) {
        var event = plan.stream().filter(candidate -> candidate.eventIndex() == actual.eventIndex()).findFirst()
          .orElseThrow();
        records.add(dsl.newRecord(Tables.JOURNEY_EVENT_ACTUAL)
          .setJourneyId(journeyId)
          .setEventIndex(actual.eventIndex())
          .setCreatedDay(createdDay)
          .setServerId(this.serverId)
          .setPointId(event.pointId())
          .setEventType(event.eventType())
          .setActualTime(actual.actualTime())
          .setRealtimeTrack(actual.realtimeTrack())
          .setRealtimePlatform(actual.realtimePlatform()));
      }

      if (this.vehicleStatus != null) {
        var railcarIds = this.vehicles.stream().map(JourneyVehicle::railcarId).distinct().toArray(UUID[]::new);
        records.add(dsl.newRecord(Tables.JOURNEY_VEHICLE_SEQUENCE)
          .setJourneyId(journeyId)
          .setCreatedDay(createdDay)
          .setResolveKey("test_" + this.number)
          .setStatus(this.vehicleStatus)
          .setVehicles(this.vehicles)
          .setRailcarIds(railcarIds)
          .setUpdatedAt(this.updatedAt));
      }

      records.forEach(TableRecord::insert);
      return journeyId;
    }

    private List<JourneyPlanEvent> playableEvents() {
      var sortedEvents = this.events.stream().sorted(Comparator.comparingInt(JourneyPlanEvent::eventIndex)).toList();
      var outside = Set.copyOf(this.eventsOutsidePlayableArea);
      var result = new ArrayList<JourneyPlanEvent>();
      var previousInside = false;
      for (var event : sortedEvents) {
        var inside = !outside.contains(event.eventIndex());
        result.add(new JourneyPlanEvent(
          event.eventIndex(),
          event.pointId(),
          event.eventType(),
          event.scheduledTime(),
          event.stopType(),
          event.scheduledTrack(),
          event.scheduledPlatform(),
          event.segmentIndex(),
          event.maxSpeed(),
          inside,
          inside && !previousInside,
          event.additional()));
        previousInside = inside;
      }
      return result;
    }
  }
}
