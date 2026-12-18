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

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.simrail.backend.api.error.InvalidRequestException;
import tools.simrail.backend.api.error.ResourceNotFoundException;
import tools.simrail.backend.api.generated.openapi.model.BoardEntry;
import tools.simrail.backend.api.generated.openapi.model.BoardSort;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;
import tools.simrail.backend.api.generated.openapi.model.JourneyTransportType;
import tools.simrail.backend.api.journey.JourneyApiMapper;
import tools.simrail.backend.api.server.ServerTimeService;
import tools.simrail.backend.common.journey.JourneyEventType;
import tools.simrail.backend.common.point.SimRailPointProvider;

/**
 * Provides the arrival and departure boards of points.
 */
@Service
public final class BoardService {

  private static final Comparator<BoardEntry> BY_SCHEDULED_TIME = Comparator
    .comparing(BoardEntry::scheduledTime)
    .thenComparing(BoardEntry::journeyId);
  private static final Comparator<BoardEntry> BY_REALTIME_TIME = Comparator
    .comparing(BoardEntry::realtimeTime)
    .thenComparing(BoardEntry::journeyId);

  private final BoardEntryResolver boardEntryResolver;
  private final JourneyApiMapper journeyApiMapper;
  private final ServerTimeService serverTimeService;
  private final SimRailPointProvider pointProvider;

  @Autowired
  BoardService(
    @NonNull BoardEntryResolver boardEntryResolver,
    @NonNull JourneyApiMapper journeyApiMapper,
    @NonNull ServerTimeService serverTimeService,
    @NonNull SimRailPointProvider pointProvider
  ) {
    this.boardEntryResolver = boardEntryResolver;
    this.journeyApiMapper = journeyApiMapper;
    this.serverTimeService = serverTimeService;
    this.pointProvider = pointProvider;
  }

  /**
   * Lists the arrivals or departures at a point.
   *
   * @param eventType the type of events to list, arrivals or departures.
   * @param pointId   the id of the point.
   * @param serverId  the id of the server.
   * @param from      the start of the time window, null for the current server time.
   * @param to        the end of the time window, null for 30 minutes after the start.
   * @param types     the transport types of the journeys to list, null or empty for all types.
   * @param sort      the time to sort the entries by.
   * @return the entries of the board, sorted by the requested time.
   * @throws InvalidRequestException   if the requested time window is invalid.
   * @throws ResourceNotFoundException if the server or point does not exist.
   */
  public @NonNull List<BoardEntry> listBoard(
    @NonNull JourneyEventType eventType,
    @NonNull UUID pointId,
    @NonNull UUID serverId,
    @Nullable LocalDateTime from,
    @Nullable LocalDateTime to,
    @Nullable Set<JourneyTransportType> types,
    @NonNull BoardSort sort
  ) {
    var serverTime = this.serverTimeService
      .findCurrentServerTime(serverId)
      .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.SERVER_NOT_FOUND, "Server", serverId));
    if (this.pointProvider.findPointByIntId(pointId).isEmpty()) {
      throw new ResourceNotFoundException(ErrorCode.POINT_NOT_FOUND, "Point", pointId);
    }

    var window = BoardTimeWindow.resolve(from, to, serverTime);
    var transportTypes = this.journeyApiMapper.toTransportTypes(types);
    var query = new BoardQuery(serverId, pointId, eventType, window, transportTypes);
    var comparator = switch (sort) {
      case SCHEDULED_TIME -> BY_SCHEDULED_TIME;
      case REALTIME_TIME -> BY_REALTIME_TIME;
    };
    return this.boardEntryResolver.listEntries(query).stream().sorted(comparator).toList();
  }
}
