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

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import tools.simrail.backend.api.configuration.CacheNames;
import tools.simrail.backend.api.generated.openapi.model.Journey;
import tools.simrail.backend.api.journey.data.JourneyDetails;
import tools.simrail.backend.api.journey.data.JourneyRepository;
import tools.simrail.backend.api.journey.domain.JourneyTimelineCalculator;

/**
 * Loads journeys from the database and derives the realtime state of their events. The live data of the journeys is not
 * included, it changes too often to be cached.
 */
@Service
public class JourneyResolver {

  private final JourneyApiMapper journeyApiMapper;
  private final JourneyRepository journeyRepository;

  @Autowired
  JourneyResolver(@NonNull JourneyApiMapper journeyApiMapper, @NonNull JourneyRepository journeyRepository) {
    this.journeyApiMapper = journeyApiMapper;
    this.journeyRepository = journeyRepository;
  }

  /**
   * Finds the journey with the given id, without live data.
   *
   * @param id the id of the journey.
   * @return an optional holding the journey with the given id, empty if no such journey exists.
   */
  @Cacheable(cacheNames = CacheNames.JOURNEYS, sync = true)
  public @NonNull Optional<Journey> findJourney(@NonNull UUID id) {
    return this.journeyRepository.findDetailsById(id).map(this::toJourney);
  }

  /**
   * Finds the journeys with the given ids, without live data. Unknown ids are ignored.
   *
   * @param ids the ids of the journeys.
   * @return the journeys with the given ids, in no particular order.
   */
  public @NonNull List<Journey> findJourneys(@NonNull Collection<UUID> ids) {
    return this.journeyRepository.findDetailsByIds(ids).stream().map(this::toJourney).toList();
  }

  /**
   * Derives the realtime state of the events of the given journey and maps it to the api model.
   *
   * @param details the journey to map.
   * @return the given journey as api model.
   */
  private @NonNull Journey toJourney(@NonNull JourneyDetails details) {
    var timeline = JourneyTimelineCalculator.calculate(details.events(), details.actuals(), details.status());
    return this.journeyApiMapper.toJourney(details, timeline, details.id());
  }
}
