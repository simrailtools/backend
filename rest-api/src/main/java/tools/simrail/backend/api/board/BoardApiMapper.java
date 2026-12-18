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

import org.jspecify.annotations.NonNull;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import tools.simrail.backend.api.generated.openapi.model.BoardEntry;
import tools.simrail.backend.api.generated.openapi.model.BoardViaEvent;
import tools.simrail.backend.api.journey.JourneyApiMapper;
import tools.simrail.backend.api.journey.JourneyPointMapper;
import tools.simrail.backend.api.journey.PassengerStops;
import tools.simrail.backend.api.journey.domain.JourneyTimelineEvent;
import tools.simrail.backend.common.journey.JourneyIds;

/**
 * Maps board entries to the generated api models.
 */
@Mapper(
  uses = {JourneyApiMapper.class, JourneyPointMapper.class},
  imports = {PassengerStops.class, JourneyIds.class})
public interface BoardApiMapper {

  /**
   * Maps the given board entry to the api model.
   */
  @Mapping(target = "cancelled", source = "event.cancelled")
  @Mapping(target = "stopType", source = "event.plan.stopType")
  @Mapping(target = "maxSpeed", source = "event.plan.maxSpeed")
  @Mapping(target = "realtimeTime", source = "event.realtimeTime")
  @Mapping(target = "additional", source = "event.plan.additional")
  @Mapping(target = "scheduledTime", source = "event.plan.scheduledTime")
  @Mapping(target = "realtimeTimeType", source = "event.realtimeTimeType")
  @Mapping(target = "realtimePassengerStop", expression = "java(PassengerStops.realtime(entry.event()))")
  @Mapping(target = "scheduledPassengerStop", expression = "java(PassengerStops.scheduled(entry.event().plan()))")
  @Mapping(target = "eventId", expression = "java(JourneyIds.eventId(entry.journeyId(), entry.event().plan()))")
  @NonNull BoardEntry toEntry(@NonNull BoardEntryData entry);

  /**
   * Maps the given via event to the api model.
   */
  @Mapping(target = "cancelled", source = "cancelled")
  @Mapping(target = "pointId", source = "plan.pointId")
  @Mapping(target = "additional", source = "plan.additional")
  @Mapping(target = "pointName", source = "plan.pointId", qualifiedByName = "pointName")
  @Mapping(target = "passengerStop", expression = "java(PassengerStops.isScheduledPassengerStop(event.plan()))")
  @NonNull BoardViaEvent toViaEvent(@NonNull JourneyTimelineEvent event);
}
