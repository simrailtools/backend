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

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.simrail.backend.api.error.ResourceNotFoundException;
import tools.simrail.backend.api.generated.openapi.model.ActiveJourney;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;
import tools.simrail.backend.api.generated.openapi.model.Journey;
import tools.simrail.backend.api.journey.data.JourneySummaryData;
import tools.simrail.backend.api.journey.data.JourneySummaryRepository;
import tools.simrail.backend.api.server.ServerTimeService;
import tools.simrail.backend.common.proto.EventBusProto;

/**
 * Provides journeys including their live data.
 */
@Service
public final class JourneyService {

  private static final Comparator<JourneySummaryData> BY_DEPARTURE = Comparator
    .comparing((JourneySummaryData summary) -> summary.origin().scheduledTime())
    .thenComparing(JourneySummaryData::id);

  private final JourneyResolver journeyResolver;
  private final JourneyApiMapper journeyApiMapper;
  private final ServerTimeService serverTimeService;
  private final ActiveJourneyLookup activeJourneyLookup;
  private final JourneySummaryRepository summaryRepository;

  @Autowired
  JourneyService(
    @NonNull JourneyResolver journeyResolver,
    @NonNull JourneyApiMapper journeyApiMapper,
    @NonNull ServerTimeService serverTimeService,
    @NonNull ActiveJourneyLookup activeJourneyLookup,
    @NonNull JourneySummaryRepository summaryRepository
  ) {
    this.journeyResolver = journeyResolver;
    this.journeyApiMapper = journeyApiMapper;
    this.serverTimeService = serverTimeService;
    this.activeJourneyLookup = activeJourneyLookup;
    this.summaryRepository = summaryRepository;
  }

  /**
   * Get the later one of the given time and the time when the given live data frame was created.
   *
   * @param time  the time to compare.
   * @param frame the live data frame to compare.
   * @return the later one of the given time and the creation time of the given frame.
   */
  private static @NonNull Instant latest(@NonNull Instant time, EventBusProto.@NonNull JourneyUpdateFrame frame) {
    var frameTime = ActiveJourneyLookup.frameTime(frame);
    return frameTime.isAfter(time) ? frameTime : time;
  }

  /**
   * Get the journey with the given id including its live data.
   *
   * @param id the id of the journey.
   * @return the journey with the given id and the time when it was last modified.
   * @throws ResourceNotFoundException if no journey with the given id exists.
   */
  public @NonNull VersionedJourney getJourney(@NonNull UUID id) {
    var journey = this.journeyResolver.findJourney(id)
      .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.JOURNEY_NOT_FOUND, "Journey", id));
    return this.withLiveData(journey);
  }

  /**
   * Get the journeys with the given ids including their live data. Unknown ids are ignored.
   *
   * @param ids the ids of the journeys.
   * @return the journeys with the given ids, in no particular order.
   */
  public @NonNull List<Journey> getJourneys(@NonNull Collection<UUID> ids) {
    return this.journeyResolver.findJourneys(ids).stream()
      .map(journey -> this.withLiveData(journey).journey())
      .toList();
  }

  /**
   * Lists the journeys that are currently driving on the given server, ordered by the scheduled time of their first
   * event.
   *
   * @param serverId the id of the server.
   * @return the journeys currently driving on the given server, including their live data.
   * @throws ResourceNotFoundException if no server with the given id exists.
   */
  public @NonNull List<ActiveJourney> listActiveJourneys(@NonNull UUID serverId) {
    if (this.serverTimeService.findCurrentServerTime(serverId).isEmpty()) {
      throw new ResourceNotFoundException(ErrorCode.SERVER_NOT_FOUND, "Server", serverId);
    }

    var liveDataByJourney = this.activeJourneyLookup.findByServerId(serverId);
    return this.summaryRepository.findSummariesByIds(liveDataByJourney.keySet()).values().stream()
      .sorted(BY_DEPARTURE)
      .map(summary -> {
        var liveData = liveDataByJourney.get(summary.id()).getJourneyData();
        return new ActiveJourney(this.journeyApiMapper.toSummary(summary), this.journeyApiMapper.toLiveData(liveData));
      })
      .toList();
  }

  /**
   * Adds the current live data to the given journey, if the journey is currently driving. The journey was modified
   * either when it was updated in the database or when its live data changed.
   *
   * @param journey the journey to add the live data to.
   * @return the journey including its live data and the time when it was last modified.
   */
  private @NonNull VersionedJourney withLiveData(@NonNull Journey journey) {
    return this.activeJourneyLookup.findByJourneyId(journey.id())
      .map(frame -> {
        var liveData = this.journeyApiMapper.toLiveData(frame.getJourneyData());
        var journeyWithLiveData = journey.toBuilder().live(liveData).build();
        return new VersionedJourney(journeyWithLiveData, latest(journey.lastUpdatedTime(), frame));
      })
      .orElseGet(() -> new VersionedJourney(journey, journey.lastUpdatedTime()));
  }

  /**
   * A journey and the time when it was last modified, including the modification of its live data.
   *
   * @param journey      the journey.
   * @param lastModified the time when the journey was last modified.
   */
  public record VersionedJourney(@NonNull Journey journey, @NonNull Instant lastModified) {

  }
}
