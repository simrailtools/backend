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

package tools.simrail.backend.api.board;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import tools.simrail.backend.api.configuration.CacheNames;
import tools.simrail.backend.api.generated.openapi.model.BoardEntry;
import tools.simrail.backend.api.journey.ActiveJourneyLookup;
import tools.simrail.backend.api.journey.data.JourneyDetails;
import tools.simrail.backend.api.journey.data.JourneyRepository;
import tools.simrail.backend.api.journey.domain.JourneyTimelineCalculator;
import tools.simrail.backend.api.journey.domain.JourneyTimelineEvent;
import tools.simrail.backend.common.journey.JourneyEventType;

/**
 * Loads the entries of arrival and departure boards. An entry is part of a board if either its scheduled or its
 * realtime time is within the time window of the board. As realtime times are derived on read, the candidates for a
 * board are collected from three sources and filtered after calculating their realtime state:
 * <ol>
 *   <li>journeys that are scheduled at the point within the window.
 *   <li>journeys that were confirmed at the point within the window.
 *   <li>journeys that are currently driving and pass the point, their predicted time might be within the window.
 * </ol>
 */
@Service
public class BoardEntryResolver {

  private final BoardApiMapper boardApiMapper;
  private final BoardRepository boardRepository;
  private final JourneyRepository journeyRepository;
  private final ActiveJourneyLookup activeJourneyLookup;

  @Autowired
  BoardEntryResolver(
    @NonNull BoardApiMapper boardApiMapper,
    @NonNull BoardRepository boardRepository,
    @NonNull JourneyRepository journeyRepository,
    @NonNull ActiveJourneyLookup activeJourneyLookup
  ) {
    this.boardApiMapper = boardApiMapper;
    this.boardRepository = boardRepository;
    this.journeyRepository = journeyRepository;
    this.activeJourneyLookup = activeJourneyLookup;
  }

  /**
   * Builds the board entry of the given journey. The entry is the first event of the journey at the point which is
   * within the time window of the board.
   *
   * @param journey the journey to build the board entry of.
   * @param query   the board query.
   * @return an optional holding the board entry of the journey, empty if the journey is not part of the board.
   */
  private static @NonNull Optional<BoardEntryData> findBoardEntry(
    @NonNull JourneyDetails journey,
    @NonNull BoardQuery query
  ) {
    var timeline = JourneyTimelineCalculator.calculate(journey.events(), journey.actuals(), journey.status());
    for (var index = 0; index < timeline.size(); index++) {
      var event = timeline.get(index);
      if (isBoardEvent(event, query)) {
        var via = query.eventType() == JourneyEventType.ARRIVAL
          ? viaEvents(timeline.subList(0, index), JourneyEventType.DEPARTURE)
          : viaEvents(timeline.subList(index + 1, timeline.size()), JourneyEventType.ARRIVAL);
        return Optional.of(new BoardEntryData(journey.id(), journey.transport(), event, via));
      }
    }
    return Optional.empty();
  }

  /**
   * Checks if the given event belongs to the board of the given query.
   *
   * @param event the event to check.
   * @param query the board query.
   * @return true if the given event belongs to the board, false otherwise.
   */
  private static boolean isBoardEvent(@NonNull JourneyTimelineEvent event, @NonNull BoardQuery query) {
    var plan = event.plan();
    return plan.pointId().equals(query.pointId())
      && plan.eventType() == query.eventType()
      && (query.window().contains(plan.scheduledTime()) || query.window().contains(event.realtimeTime()));
  }

  /**
   * Selects the via events from the given events. There is one via event per point, represented by its departure for
   * arrival boards and by its arrival for departure boards.
   *
   * @param events the events before (arrival boards) or after (departure boards) the board event.
   * @param type   the type of the events that represent a point.
   * @return the via events, ordered along the route.
   */
  private static @NonNull List<JourneyTimelineEvent> viaEvents(
    @NonNull List<JourneyTimelineEvent> events,
    @NonNull JourneyEventType type
  ) {
    return events.stream().filter(event -> event.plan().eventType() == type).toList();
  }

  /**
   * Lists the entries of the board of the given query, in no particular order.
   *
   * @param query the board query.
   * @return the entries of the board.
   */
  @Cacheable(cacheNames = CacheNames.BOARDS, sync = true)
  public @NonNull List<BoardEntry> listEntries(@NonNull BoardQuery query) {
    var candidateIds = this.findCandidateJourneyIds(query);
    return this.journeyRepository.findDetailsByIds(candidateIds).stream()
      .filter(journey -> query.types().isEmpty() || query.types().contains(journey.transport().type()))
      .map(journey -> findBoardEntry(journey, query))
      .flatMap(Optional::stream)
      .map(this.boardApiMapper::toEntry)
      .toList();
  }

  /**
   * Collects the ids of all journeys that might be part of the board, querying the three sources in parallel.
   *
   * @param query the board query.
   * @return the ids of all journeys that might be part of the board.
   */
  private @NonNull Set<UUID> findCandidateJourneyIds(@NonNull BoardQuery query) {
    try (var scope = StructuredTaskScope.<Set<UUID>>open()) {
      var scheduled = scope.fork(() -> this.boardRepository.findJourneysScheduledAt(query));
      var confirmed = scope.fork(() -> this.boardRepository.findJourneysConfirmedAt(query));
      var active = scope.fork(() -> {
        var activeJourneyIds = this.activeJourneyLookup.findByServerId(query.serverId()).keySet();
        return this.boardRepository.findJourneysPassing(query, activeJourneyIds);
      });
      scope.join();
      return Stream.of(scheduled, confirmed, active)
        .flatMap(subtask -> subtask.get().stream())
        .collect(Collectors.toSet());
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while loading the board candidates", exception);
    } catch (ExecutionException exception) {
      if (exception.getCause() instanceof RuntimeException cause) {
        throw cause;
      }
      throw new IllegalStateException("Unable to load the board candidates", exception.getCause());
    }
  }
}
