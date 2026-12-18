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
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import tools.simrail.backend.api.generated.openapi.api.BoardsV3Api;
import tools.simrail.backend.api.generated.openapi.model.BoardEntry;
import tools.simrail.backend.api.generated.openapi.model.BoardSort;
import tools.simrail.backend.api.generated.openapi.model.JourneyTransportType;
import tools.simrail.backend.common.journey.JourneyEventType;

/**
 * Implements the board routes of the api.
 */
@RestController
class BoardV3Controller implements BoardsV3Api {

  private final BoardService boardService;

  @Autowired
  BoardV3Controller(@NonNull BoardService boardService) {
    this.boardService = boardService;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<List<BoardEntry>> listArrivals(
    @NonNull UUID pointId,
    @NonNull UUID serverId,
    @Nullable LocalDateTime from,
    @Nullable LocalDateTime to,
    @Nullable Set<JourneyTransportType> types,
    @NonNull BoardSort sort
  ) {
    var arrivals = this.boardService.listBoard(JourneyEventType.ARRIVAL, pointId, serverId, from, to, types, sort);
    return ResponseEntity.ok(arrivals);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ResponseEntity<List<BoardEntry>> listDepartures(
    @NonNull UUID pointId,
    @NonNull UUID serverId,
    @Nullable LocalDateTime from,
    @Nullable LocalDateTime to,
    @Nullable Set<JourneyTransportType> types,
    @NonNull BoardSort sort
  ) {
    var departures = this.boardService.listBoard(JourneyEventType.DEPARTURE, pointId, serverId, from, to, types, sort);
    return ResponseEntity.ok(departures);
  }
}
