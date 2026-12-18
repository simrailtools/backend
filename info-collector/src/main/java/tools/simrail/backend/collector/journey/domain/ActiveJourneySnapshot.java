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

package tools.simrail.backend.collector.journey.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import tools.simrail.backend.common.journey.JourneyPlanEvent;

/**
 * The persisted state of a journey that is needed to start tracking it as active journey.
 *
 * @param journeyId             the id of the journey.
 * @param serverId              the id of the server on which the journey takes place.
 * @param createdDay            the day on which the journey was first ingested (the partition key of its events).
 * @param events                the planned events of the journey, ordered by their index.
 * @param confirmedEventIndices the indices of the events that are already confirmed.
 */
public record ActiveJourneySnapshot(
  @NonNull UUID journeyId,
  @NonNull UUID serverId,
  @NonNull LocalDate createdDay,
  @NonNull List<JourneyPlanEvent> events,
  @NonNull Set<Integer> confirmedEventIndices
) {

}
