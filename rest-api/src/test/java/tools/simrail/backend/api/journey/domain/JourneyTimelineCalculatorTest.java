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

package tools.simrail.backend.api.journey.domain;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.simrail.backend.common.journey.JourneyEventActual;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyStopType;
import tools.simrail.backend.common.journey.JourneyTimeType;

class JourneyTimelineCalculatorTest {

  private static final UUID POINT_A = UUID.randomUUID();
  private static final UUID POINT_B = UUID.randomUUID();
  private static final UUID POINT_C = UUID.randomUUID();
  private static final UUID POINT_D = UUID.randomUUID();
  private static final UUID POINT_X = UUID.randomUUID();

  private static final JourneyStatus DRIVING = new JourneyStatus(false, Instant.EPOCH, null);
  private static final JourneyStatus NOT_STARTED = new JourneyStatus(false, null, null);
  private static final JourneyStatus REMOVED = new JourneyStatus(false, Instant.EPOCH, Instant.EPOCH);
  private static final JourneyStatus CANCELLED = new JourneyStatus(true, null, null);

  private static LocalDateTime time(String time) {
    return LocalDateTime.parse("2026-12-18T" + time);
  }

  private static JourneyPlanEvent event(
    int index,
    UUID point,
    JourneyEventType type,
    String time,
    JourneyStopType stop
  ) {
    var track = stop == JourneyStopType.PASSENGER ? 1 : null;
    return new JourneyPlanEvent(index, point, type, time(time), stop, track, track, 0, 120, true, false, false);
  }

  private static JourneyPlanEvent additional(int index, UUID point, JourneyEventType type, String time) {
    return new JourneyPlanEvent(
      index,
      point,
      type,
      time(time),
      JourneyStopType.NONE,
      null,
      null,
      0,
      120,
      true,
      false,
      true);
  }

  private static JourneyEventActual actual(int index, String time) {
    return new JourneyEventActual(index, time(time), null, null);
  }

  private static JourneyEventActual actual(int index, String time, int track, int platform) {
    return new JourneyEventActual(index, time(time), track, platform);
  }

  private static List<JourneyPlanEvent> journeyWithStopTypeAtB(JourneyStopType stopTypeAtB) {
    return List.of(
      event(0, POINT_A, JourneyEventType.DEPARTURE, "10:00:00", JourneyStopType.PASSENGER),
      event(100, POINT_B, JourneyEventType.ARRIVAL, "10:10:00", stopTypeAtB),
      event(101, POINT_B, JourneyEventType.DEPARTURE, "10:15:00", stopTypeAtB),
      event(200, POINT_C, JourneyEventType.ARRIVAL, "10:20:00", JourneyStopType.NONE),
      event(201, POINT_C, JourneyEventType.DEPARTURE, "10:20:00", JourneyStopType.NONE),
      event(300, POINT_D, JourneyEventType.ARRIVAL, "10:30:00", JourneyStopType.PASSENGER));
  }

  private static List<JourneyPlanEvent> journey() {
    return journeyWithStopTypeAtB(JourneyStopType.PASSENGER);
  }

  @Test
  void eventsWithoutActualsUseTheirScheduledTime() {
    var timeline = JourneyTimelineCalculator.calculate(journey(), List.of(), NOT_STARTED);
    Assertions.assertThat(timeline)
      .extracting(
        event -> event.plan().eventIndex(),
        JourneyTimelineEvent::realtimeTime,
        JourneyTimelineEvent::realtimeTimeType,
        JourneyTimelineEvent::cancelled)
      .containsExactly(
        Assertions.tuple(0, time("10:00:00"), JourneyTimeType.SCHEDULE, false),
        Assertions.tuple(100, time("10:10:00"), JourneyTimeType.SCHEDULE, false),
        Assertions.tuple(101, time("10:15:00"), JourneyTimeType.SCHEDULE, false),
        Assertions.tuple(200, time("10:20:00"), JourneyTimeType.SCHEDULE, false),
        Assertions.tuple(201, time("10:20:00"), JourneyTimeType.SCHEDULE, false),
        Assertions.tuple(300, time("10:30:00"), JourneyTimeType.SCHEDULE, false));
  }

  @Test
  void eventsAreReturnedOrderedByTheirIndex() {
    var events = journey().reversed();
    var timeline = JourneyTimelineCalculator.calculate(events, List.of(), NOT_STARTED);
    Assertions.assertThat(timeline).extracting(event -> event.plan().eventIndex())
      .containsExactly(0, 100, 101, 200, 201, 300);
  }

  @Nested
  class Predictions {

    @Test
    void predictionsStopOnceTheJourneyIsBackOnSchedule() {
      var actuals = List.of(actual(0, "10:03:10"));
      var timeline = JourneyTimelineCalculator.calculate(journey(), actuals, DRIVING);
      Assertions.assertThat(timeline)
        .extracting(JourneyTimelineEvent::realtimeTime, JourneyTimelineEvent::realtimeTimeType)
        .containsExactly(
          Assertions.tuple(time("10:03:10"), JourneyTimeType.REAL),
          Assertions.tuple(time("10:13:00"), JourneyTimeType.PREDICTION),
          Assertions.tuple(time("10:15:00"), JourneyTimeType.PREDICTION),
          Assertions.tuple(time("10:20:00"), JourneyTimeType.SCHEDULE),
          Assertions.tuple(time("10:20:00"), JourneyTimeType.SCHEDULE),
          Assertions.tuple(time("10:30:00"), JourneyTimeType.SCHEDULE));
    }

    @Test
    void delaysArePropagatedUntilTheLastEvent() {
      var actuals = List.of(actual(0, "10:20:00"));
      var timeline = JourneyTimelineCalculator.calculate(journey(), actuals, DRIVING);
      Assertions.assertThat(timeline)
        .extracting(JourneyTimelineEvent::realtimeTime, JourneyTimelineEvent::realtimeTimeType)
        .containsExactly(
          Assertions.tuple(time("10:20:00"), JourneyTimeType.REAL),
          Assertions.tuple(time("10:30:00"), JourneyTimeType.PREDICTION),
          Assertions.tuple(time("10:31:00"), JourneyTimeType.PREDICTION),
          Assertions.tuple(time("10:36:00"), JourneyTimeType.PREDICTION),
          Assertions.tuple(time("10:37:00"), JourneyTimeType.PREDICTION),
          Assertions.tuple(time("10:47:00"), JourneyTimeType.PREDICTION));
    }

    @Test
    void predictionsAreBasedOnTheLastConfirmedEvent() {
      var actuals = List.of(actual(0, "10:20:00"), actual(100, "10:11:00"));
      var timeline = JourneyTimelineCalculator.calculate(journey(), actuals, DRIVING);
      Assertions.assertThat(timeline)
        .extracting(JourneyTimelineEvent::realtimeTime, JourneyTimelineEvent::realtimeTimeType)
        .containsExactly(
          Assertions.tuple(time("10:20:00"), JourneyTimeType.REAL),
          Assertions.tuple(time("10:11:00"), JourneyTimeType.REAL),
          Assertions.tuple(time("10:15:00"), JourneyTimeType.PREDICTION),
          Assertions.tuple(time("10:20:00"), JourneyTimeType.SCHEDULE),
          Assertions.tuple(time("10:20:00"), JourneyTimeType.SCHEDULE),
          Assertions.tuple(time("10:30:00"), JourneyTimeType.SCHEDULE));
    }

    @Test
    void technicalStopsCanBeSkippedEntirely() {
      var events = journeyWithStopTypeAtB(JourneyStopType.TECHNICAL);
      var smallDelay = JourneyTimelineCalculator.calculate(events, List.of(actual(100, "10:14:00")), DRIVING);
      Assertions.assertThat(smallDelay.get(2).realtimeTime()).isEqualTo(time("10:15:00"));

      var largeDelay = JourneyTimelineCalculator.calculate(events, List.of(actual(100, "10:18:00")), DRIVING);
      Assertions.assertThat(largeDelay.get(2).realtimeTime()).isEqualTo(time("10:18:00"));
      Assertions.assertThat(largeDelay.get(2).realtimeTimeType()).isEqualTo(JourneyTimeType.PREDICTION);
    }

    @Test
    void shortPassengerStopsCannotReduceTheDelay() {
      var events = List.of(
        event(100, POINT_B, JourneyEventType.ARRIVAL, "10:10:00", JourneyStopType.PASSENGER),
        event(101, POINT_B, JourneyEventType.DEPARTURE, "10:11:00", JourneyStopType.PASSENGER));

      var late = JourneyTimelineCalculator.calculate(events, List.of(actual(100, "10:13:20")), DRIVING);
      Assertions.assertThat(late.get(1).realtimeTime()).isEqualTo(time("10:14:00"));

      var early = JourneyTimelineCalculator.calculate(events, List.of(actual(100, "10:08:00")), DRIVING);
      Assertions.assertThat(early.get(1).realtimeTime()).isEqualTo(time("10:11:00"));
    }

    @Test
    void driveTimeIsNotReducedBelowZero() {
      var events = List.of(
        event(0, POINT_A, JourneyEventType.DEPARTURE, "10:00:00", JourneyStopType.PASSENGER),
        event(100, POINT_B, JourneyEventType.ARRIVAL, "10:00:00", JourneyStopType.NONE));
      var timeline = JourneyTimelineCalculator.calculate(events, List.of(actual(0, "10:02:10")), DRIVING);
      Assertions.assertThat(timeline.get(1).realtimeTime()).isEqualTo(time("10:02:00"));
    }

    @Test
    void additionalEventsArePartOfThePrediction() {
      var events = List.of(
        event(0, POINT_A, JourneyEventType.DEPARTURE, "10:00:00", JourneyStopType.PASSENGER),
        additional(1, POINT_X, JourneyEventType.ARRIVAL, "10:05:00"),
        additional(2, POINT_X, JourneyEventType.DEPARTURE, "10:05:00"),
        event(100, POINT_B, JourneyEventType.ARRIVAL, "10:10:00", JourneyStopType.PASSENGER));
      var actuals = List.of(actual(0, "10:00:00"), actual(1, "10:05:00"));
      var timeline = JourneyTimelineCalculator.calculate(events, actuals, DRIVING);
      Assertions.assertThat(timeline)
        .extracting(JourneyTimelineEvent::realtimeTime, JourneyTimelineEvent::realtimeTimeType,
          JourneyTimelineEvent::cancelled)
        .containsExactly(
          Assertions.tuple(time("10:00:00"), JourneyTimeType.REAL, false),
          Assertions.tuple(time("10:05:00"), JourneyTimeType.REAL, false),
          Assertions.tuple(time("10:06:00"), JourneyTimeType.PREDICTION, false),
          Assertions.tuple(time("10:11:00"), JourneyTimeType.PREDICTION, false));
    }
  }

  @Nested
  class Rounding {

    @Test
    void timesBeforeTheHalfMinuteAreRoundedDown() {
      Assertions.assertThat(JourneyTimelineCalculator.roundToMinute(time("10:00:00"))).isEqualTo(time("10:00:00"));
      Assertions.assertThat(JourneyTimelineCalculator.roundToMinute(time("10:00:29"))).isEqualTo(time("10:00:00"));
      Assertions.assertThat(JourneyTimelineCalculator.roundToMinute(time("10:00:29.999"))).isEqualTo(time("10:00:00"));
    }

    @Test
    void timesFromTheHalfMinuteAreRoundedUp() {
      Assertions.assertThat(JourneyTimelineCalculator.roundToMinute(time("10:00:30"))).isEqualTo(time("10:01:00"));
      Assertions.assertThat(JourneyTimelineCalculator.roundToMinute(time("10:00:59.999"))).isEqualTo(time("10:01:00"));
      Assertions.assertThat(JourneyTimelineCalculator.roundToMinute(time("23:59:45")))
        .isEqualTo(time("23:59:00").plusMinutes(1));
    }

    @Test
    void convergenceIsCheckedOnTheUnroundedPrediction() {
      var actuals = List.of(actual(0, "10:00:20"));
      var events = List.of(
        event(0, POINT_A, JourneyEventType.DEPARTURE, "10:00:00", JourneyStopType.PASSENGER),
        event(100, POINT_B, JourneyEventType.ARRIVAL, "10:10:00", JourneyStopType.NONE),
        event(101, POINT_B, JourneyEventType.DEPARTURE, "10:10:00", JourneyStopType.NONE));
      var timeline = JourneyTimelineCalculator.calculate(events, actuals, DRIVING);
      Assertions.assertThat(timeline)
        .extracting(JourneyTimelineEvent::realtimeTime, JourneyTimelineEvent::realtimeTimeType)
        .containsExactly(
          Assertions.tuple(time("10:00:20"), JourneyTimeType.REAL),
          Assertions.tuple(time("10:10:00"), JourneyTimeType.PREDICTION),
          Assertions.tuple(time("10:11:00"), JourneyTimeType.PREDICTION));
    }
  }

  @Nested
  class Cancellation {

    @Test
    void unconfirmedEventsBeforeAConfirmedEventAreCancelled() {
      var actuals = List.of(actual(0, "10:00:00"), actual(200, "10:19:00"));
      var timeline = JourneyTimelineCalculator.calculate(journey(), actuals, DRIVING);
      Assertions.assertThat(timeline)
        .extracting(
          event -> event.plan().eventIndex(),
          JourneyTimelineEvent::realtimeTimeType,
          JourneyTimelineEvent::cancelled)
        .containsExactly(
          Assertions.tuple(0, JourneyTimeType.REAL, false),
          Assertions.tuple(100, JourneyTimeType.SCHEDULE, true),
          Assertions.tuple(101, JourneyTimeType.SCHEDULE, true),
          Assertions.tuple(200, JourneyTimeType.REAL, false),
          Assertions.tuple(201, JourneyTimeType.PREDICTION, false),
          Assertions.tuple(300, JourneyTimeType.PREDICTION, false));
    }

    @Test
    void eventsAfterTheLastConfirmedEventOfARemovedJourneyAreCancelled() {
      var actuals = List.of(actual(0, "10:05:00"));
      var timeline = JourneyTimelineCalculator.calculate(journey(), actuals, REMOVED);
      Assertions.assertThat(timeline)
        .extracting(JourneyTimelineEvent::realtimeTimeType, JourneyTimelineEvent::cancelled)
        .containsExactly(
          Assertions.tuple(JourneyTimeType.REAL, false),
          Assertions.tuple(JourneyTimeType.SCHEDULE, true),
          Assertions.tuple(JourneyTimeType.SCHEDULE, true),
          Assertions.tuple(JourneyTimeType.SCHEDULE, true),
          Assertions.tuple(JourneyTimeType.SCHEDULE, true),
          Assertions.tuple(JourneyTimeType.SCHEDULE, true));
    }

    @Test
    void removedJourneyThatReachedItsDestinationHasNoCancelledEvents() {
      var actuals = journey().stream().map(event -> actual(event.eventIndex(), "10:30:00")).toList();
      var timeline = JourneyTimelineCalculator.calculate(journey(), actuals, REMOVED);
      Assertions.assertThat(timeline).noneMatch(JourneyTimelineEvent::cancelled);
    }

    @Test
    void removedJourneyWithoutConfirmedEventsHasNoCancelledEvents() {
      var timeline = JourneyTimelineCalculator.calculate(journey(), List.of(), REMOVED);
      Assertions.assertThat(timeline).noneMatch(JourneyTimelineEvent::cancelled);
    }

    @Test
    void allEventsOfACancelledJourneyAreCancelled() {
      var timeline = JourneyTimelineCalculator.calculate(journey(), List.of(), CANCELLED);
      Assertions.assertThat(timeline)
        .allMatch(JourneyTimelineEvent::cancelled)
        .allMatch(event -> event.realtimeTimeType() == JourneyTimeType.SCHEDULE);
    }

    @Test
    void cancellationRuleWorksWithTheLastConfirmedIndexOnly() {
      Assertions.assertThat(JourneyTimelineCalculator.isCancelled(0, false, 100, DRIVING)).isTrue();
      Assertions.assertThat(JourneyTimelineCalculator.isCancelled(0, true, 100, DRIVING)).isFalse();
      Assertions.assertThat(JourneyTimelineCalculator.isCancelled(300, false, 100, DRIVING)).isFalse();
      Assertions.assertThat(JourneyTimelineCalculator.isCancelled(300, false, 100, REMOVED)).isTrue();
      Assertions.assertThat(JourneyTimelineCalculator.isCancelled(300, false, null, REMOVED)).isFalse();
      Assertions.assertThat(JourneyTimelineCalculator.isCancelled(0, false, null, CANCELLED)).isTrue();
    }
  }

  @Nested
  class RealtimeStopInfo {

    @Test
    void confirmedEventsUseTheTrackOfTheirActual() {
      var actuals = List.of(actual(0, "10:00:00", 3, 2));
      var timeline = JourneyTimelineCalculator.calculate(journey(), actuals, DRIVING);
      Assertions.assertThat(timeline.getFirst().realtimeTrack()).isEqualTo(3);
      Assertions.assertThat(timeline.getFirst().realtimePlatform()).isEqualTo(2);
    }

    @Test
    void departuresUseTheTrackOfTheConfirmedArrivalAtTheSamePoint() {
      var actuals = List.of(actual(0, "10:00:00"), actual(100, "10:10:00", 4, 2));
      var beforeDeparture = JourneyTimelineCalculator.calculate(journey(), actuals, DRIVING);
      Assertions.assertThat(beforeDeparture)
        .extracting(
          event -> event.plan().eventIndex(),
          JourneyTimelineEvent::realtimeTrack,
          JourneyTimelineEvent::realtimePlatform)
        .containsExactly(
          Assertions.tuple(0, null, null),
          Assertions.tuple(100, 4, 2),
          Assertions.tuple(101, 4, 2),
          Assertions.tuple(200, null, null),
          Assertions.tuple(201, null, null),
          Assertions.tuple(300, null, null));

      var departed = List.of(actual(0, "10:00:00"), actual(100, "10:10:00", 4, 2), actual(101, "10:15:00"));
      var afterDeparture = JourneyTimelineCalculator.calculate(journey(), departed, DRIVING);
      Assertions.assertThat(afterDeparture.get(2).realtimeTrack()).isEqualTo(4);
      Assertions.assertThat(afterDeparture.get(2).realtimePlatform()).isEqualTo(2);
    }

    @Test
    void unconfirmedArrivalsHaveNoRealtimeTrack() {
      var timeline = JourneyTimelineCalculator.calculate(journey(), List.of(actual(0, "10:00:00", 1, 1)), DRIVING);
      Assertions.assertThat(timeline.get(1).realtimeTrack()).isNull();
      Assertions.assertThat(timeline.get(2).realtimeTrack()).isNull();
    }
  }
}
