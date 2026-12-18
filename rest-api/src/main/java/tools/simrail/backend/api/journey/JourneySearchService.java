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

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.simrail.backend.api.error.InvalidRequestException;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;
import tools.simrail.backend.api.generated.openapi.model.JourneyPlayableEntry;
import tools.simrail.backend.api.generated.openapi.model.JourneyPlayableEntryPage;
import tools.simrail.backend.api.generated.openapi.model.JourneySummaryPage;
import tools.simrail.backend.api.generated.openapi.model.JourneyTransportType;
import tools.simrail.backend.api.journey.data.JourneyKey;
import tools.simrail.backend.api.journey.data.JourneySearchRepository;
import tools.simrail.backend.api.journey.data.JourneySummaryRepository;
import tools.simrail.backend.api.journey.data.PlayableEntry;
import tools.simrail.backend.api.journey.data.TransportFilter;
import tools.simrail.backend.api.pagination.KeysetPage;
import tools.simrail.backend.api.server.ServerTimeService;

/**
 * Searches journeys and returns them page by page. Requests that rely on the current time of a server which is not
 * known return an empty page.
 */
@Service
public final class JourneySearchService {

  private static final Duration MAX_TIME_WINDOW = Duration.ofDays(1);
  private static final Duration DEFAULT_TIME_WINDOW = Duration.ofMinutes(30);

  private final JourneyApiMapper journeyApiMapper;
  private final ServerTimeService serverTimeService;
  private final JourneySearchRepository searchRepository;
  private final JourneySummaryRepository summaryRepository;

  @Autowired
  JourneySearchService(
    @NonNull JourneyApiMapper journeyApiMapper,
    @NonNull ServerTimeService serverTimeService,
    @NonNull JourneySearchRepository searchRepository,
    @NonNull JourneySummaryRepository summaryRepository
  ) {
    this.journeyApiMapper = journeyApiMapper;
    this.serverTimeService = serverTimeService;
    this.searchRepository = searchRepository;
    this.summaryRepository = summaryRepository;
  }

  /**
   * Searches the journeys of a server by the number or line of their train.
   *
   * @param serverId the id of the server.
   * @param date     the date on which the journeys drive, null for the current date of the server.
   * @param number   the number of the train, null to not filter by number.
   * @param line     the line served by the train, null to not filter by line.
   * @param category the category of the train, null to not filter by category.
   * @param types    the transport types of the train, null or empty to not filter by type.
   * @param cursor   the cursor of the previous page, null for the first page.
   * @param limit    the maximum number of journeys to return.
   * @return the requested page of matching journeys.
   * @throws InvalidRequestException if neither number nor line is given or if the cursor is invalid.
   */
  public @NonNull JourneySummaryPage searchByTransport(
    @NonNull UUID serverId,
    @Nullable LocalDate date,
    @Nullable String number,
    @Nullable String line,
    @Nullable String category,
    @Nullable Set<JourneyTransportType> types,
    @Nullable String cursor,
    int limit
  ) {
    if (number == null && line == null) {
      throw new InvalidRequestException(ErrorCode.MISSING_SEARCH_CRITERIA, "Either number or line must be given");
    }

    var after = cursor == null ? null : JourneyKey.fromCursor(cursor);
    var filter = this.toTransportFilter(category, types);
    return this.resolveDate(serverId, date)
      .map(day -> {
        var fetchSize = KeysetPage.fetchSize(limit);
        return this.searchRepository.findByTransport(serverId, day, number, line, filter, after, fetchSize);
      })
      .map(keys -> this.toSummaryPage(keys, limit))
      .orElseGet(() -> new JourneySummaryPage(List.of(), null));
  }

  /**
   * Searches the journeys of a server whose vehicle composition contains all the given railcars.
   *
   * @param serverId   the id of the server.
   * @param railcarIds the ids of the railcars that must all be part of the composition.
   * @param date       the date on which the journeys drive, null for the current date of the server.
   * @param category   the category of the train, null to not filter by category.
   * @param types      the transport types of the train, null or empty to not filter by type.
   * @param cursor     the cursor of the previous page, null for the first page.
   * @param limit      the maximum number of journeys to return.
   * @return the requested page of matching journeys.
   * @throws InvalidRequestException if the cursor is invalid.
   */
  public @NonNull JourneySummaryPage searchByRailcars(
    @NonNull UUID serverId,
    @NonNull Set<UUID> railcarIds,
    @Nullable LocalDate date,
    @Nullable String category,
    @Nullable Set<JourneyTransportType> types,
    @Nullable String cursor,
    int limit
  ) {
    var after = cursor == null ? null : JourneyKey.fromCursor(cursor);
    var filter = this.toTransportFilter(category, types);
    return this.resolveDate(serverId, date)
      .map(day -> {
        var fetchSize = KeysetPage.fetchSize(limit);
        return this.searchRepository.findByRailcars(serverId, day, railcarIds, filter, after, fetchSize);
      })
      .map(keys -> this.toSummaryPage(keys, limit))
      .orElseGet(() -> new JourneySummaryPage(List.of(), null));
  }

  /**
   * Lists the entries of journeys into the playable area within the given time window.
   *
   * @param serverId the id of the server.
   * @param from     the start of the time window (inclusive), null for the current time of the server.
   * @param to       the end of the time window (exclusive), null for 30 minutes after the start.
   * @param category the category of the train, null to not filter by category.
   * @param types    the transport types of the train, null or empty to not filter by type.
   * @param cursor   the cursor of the previous page, null for the first page.
   * @param limit    the maximum number of entries to return.
   * @return the requested page of playable entries.
   * @throws InvalidRequestException if the time window or the cursor is invalid.
   */
  public @NonNull JourneyPlayableEntryPage listPlayableEntries(
    @NonNull UUID serverId,
    @Nullable LocalDateTime from,
    @Nullable LocalDateTime to,
    @Nullable String category,
    @Nullable Set<JourneyTransportType> types,
    @Nullable String cursor,
    int limit
  ) {
    var start = from != null ? Optional.of(from) : this.serverTimeService.findCurrentServerTime(serverId);
    if (start.isEmpty()) {
      return new JourneyPlayableEntryPage(List.of(), null);
    }

    var windowStart = start.get();
    var windowEnd = Objects.requireNonNullElseGet(to, () -> windowStart.plus(DEFAULT_TIME_WINDOW));
    if (!windowEnd.isAfter(windowStart) || Duration.between(windowStart, windowEnd).compareTo(MAX_TIME_WINDOW) > 0) {
      throw new InvalidRequestException(
        ErrorCode.INVALID_TIME_WINDOW,
        "The time window must end after it starts and must be at most 1 day long");
    }

    var fetchSize = KeysetPage.fetchSize(limit);
    var filter = this.toTransportFilter(category, types);
    var after = cursor == null ? null : PlayableEntry.Key.fromCursor(cursor);
    var entries = this.searchRepository.findPlayableEntries(serverId, windowStart, windowEnd, filter, after, fetchSize);
    var page = KeysetPage.of(entries, limit, entry -> entry.key().toCursor());

    var journeyIds = page.items().stream().map(PlayableEntry::journeyId).distinct().toList();
    var summaries = this.summaryRepository.findSummariesByIds(journeyIds);
    var items = page.items().stream()
      .filter(entry -> summaries.containsKey(entry.journeyId()))
      .map(entry -> {
        var summary = summaries.get(entry.journeyId());
        var entryCancelled = summary.isCancelled(entry.event().eventIndex(), entry.confirmed());
        return new JourneyPlayableEntry(
          this.journeyApiMapper.toSummary(summary),
          this.journeyApiMapper.toEventSummary(entry.event(), entryCancelled));
      })
      .toList();
    return new JourneyPlayableEntryPage(items, page.nextCursor());
  }

  /**
   * Resolves the date to search on, defaulting to the current date of the server.
   *
   * @param serverId the id of the server.
   * @param date     the requested date, null to use the current date of the server.
   * @return an optional holding the date to search on, empty if no date was given and the server is unknown.
   */
  private @NonNull Optional<LocalDate> resolveDate(@NonNull UUID serverId, @Nullable LocalDate date) {
    if (date != null) {
      return Optional.of(date);
    }
    return this.serverTimeService.findCurrentServerTime(serverId).map(LocalDateTime::toLocalDate);
  }

  /**
   * Builds the transport filter for the given request parameters.
   *
   * @param category the requested category, can be null.
   * @param types    the requested transport types, can be null.
   * @return the transport filter for the given request parameters.
   */
  private @NonNull TransportFilter toTransportFilter(
    @Nullable String category,
    @Nullable Set<JourneyTransportType> types
  ) {
    return new TransportFilter(category, this.journeyApiMapper.toTransportTypes(types));
  }

  /**
   * Loads the summaries of the journeys with the given keys and builds a page from them.
   *
   * @param keys  the keys of the journeys, one more than the limit if there is a next page.
   * @param limit the maximum number of journeys on the page.
   * @return a page holding the summaries of the journeys with the given keys.
   */
  private @NonNull JourneySummaryPage toSummaryPage(@NonNull List<JourneyKey> keys, int limit) {
    var page = KeysetPage.of(keys, limit, JourneyKey::toCursor);
    var ids = page.items().stream().map(JourneyKey::journeyId).toList();
    var summaries = this.summaryRepository.findSummariesByIds(ids);
    var items = page.items().stream()
      .map(key -> summaries.get(key.journeyId()))
      .filter(Objects::nonNull)
      .map(this.journeyApiMapper::toSummary)
      .toList();
    return new JourneySummaryPage(items, page.nextCursor());
  }
}
