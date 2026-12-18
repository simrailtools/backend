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

import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.journey.JourneyTimeType;

/**
 * A planned event of a journey together with its derived realtime state.
 *
 * @param plan             the planned event.
 * @param realtimeTime     the realtime time of the event, its precision is described by the realtime time type.
 * @param realtimeTimeType the precision of the realtime time.
 * @param cancelled        if the event is canceled and will not happen.
 * @param realtimeTrack    the track where the journey actually stopped, null if unknown.
 * @param realtimePlatform the platform where the journey actually stopped, null if unknown.
 */
public record JourneyTimelineEvent(
  @NonNull JourneyPlanEvent plan,
  @NonNull LocalDateTime realtimeTime,
  @NonNull JourneyTimeType realtimeTimeType,
  boolean cancelled,
  @Nullable Integer realtimeTrack,
  @Nullable Integer realtimePlatform
) {

}
