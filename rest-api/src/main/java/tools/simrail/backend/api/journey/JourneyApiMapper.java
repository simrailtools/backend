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

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import tools.simrail.backend.api.generated.openapi.model.Journey;
import tools.simrail.backend.api.generated.openapi.model.JourneyEvent;
import tools.simrail.backend.api.generated.openapi.model.JourneyEventSummary;
import tools.simrail.backend.api.generated.openapi.model.JourneyLiveData;
import tools.simrail.backend.api.generated.openapi.model.JourneySignal;
import tools.simrail.backend.api.generated.openapi.model.JourneySummary;
import tools.simrail.backend.api.generated.openapi.model.JourneyTransport;
import tools.simrail.backend.api.generated.openapi.model.JourneyTransportType;
import tools.simrail.backend.api.journey.data.JourneyDetails;
import tools.simrail.backend.api.journey.data.JourneySummaryData;
import tools.simrail.backend.api.journey.domain.JourneyTimelineEvent;
import tools.simrail.backend.api.shared.CommonApiMapper;
import tools.simrail.backend.common.journey.JourneyIds;
import tools.simrail.backend.common.journey.JourneyPlanEvent;
import tools.simrail.backend.common.proto.EventBusProto;

/**
 * Maps journeys, their events and their live data to the generated api models.
 */
@Mapper(
  uses = {CommonApiMapper.class, JourneyPointMapper.class},
  imports = {PassengerStops.class, JourneyIds.class})
public interface JourneyApiMapper {

  /**
   * Maps the given journey and its calculated timeline to a journey, without live data.
   */
  @Mapping(target = "live", ignore = true)
  @Mapping(target = "events", source = "timeline")
  @Mapping(target = "lastUpdatedTime", source = "details.updatedAt")
  @NonNull Journey toJourney(
    @NonNull JourneyDetails details,
    @NonNull List<JourneyTimelineEvent> timeline,
    @Context @NonNull UUID journeyId);

  /**
   * Maps the given event with its realtime state to a journey event.
   */
  @Mapping(target = "point", source = "plan")
  @Mapping(target = "type", source = "plan.eventType")
  @Mapping(target = "stopType", source = "plan.stopType")
  @Mapping(target = "maxSpeed", source = "plan.maxSpeed")
  @Mapping(target = "additional", source = "plan.additional")
  @Mapping(target = "scheduledTime", source = "plan.scheduledTime")
  @Mapping(target = "id", expression = "java(JourneyIds.eventId(journeyId, event.plan()))")
  @Mapping(target = "realtimePassengerStop", expression = "java(PassengerStops.realtime(event))")
  @Mapping(target = "scheduledPassengerStop", expression = "java(PassengerStops.scheduled(event.plan()))")
  @NonNull JourneyEvent toEvent(@NonNull JourneyTimelineEvent event, @Context @NonNull UUID journeyId);

  /**
   * Maps the given journey summary to the api model.
   */
  @Mapping(target = "origin", expression = "java(toEventSummary(summary.origin(), summary.originCancelled()))")
  @Mapping(
    target = "destination",
    expression = "java(toEventSummary(summary.destination(), summary.destinationCancelled()))")
  @NonNull JourneySummary toSummary(@NonNull JourneySummaryData summary);

  /**
   * Maps the given event and its cancellation state to a short event summary.
   */
  @Mapping(target = "point", source = "event")
  @Mapping(target = "cancelled", source = "cancelled")
  @Mapping(target = "scheduledTime", source = "event.scheduledTime")
  @NonNull JourneyEventSummary toEventSummary(@NonNull JourneyPlanEvent event, boolean cancelled);

  /**
   * Maps the given transport to the api model.
   */
  @NonNull JourneyTransport toTransport(tools.simrail.backend.common.journey.@NonNull JourneyTransport transport);

  /**
   * Maps the given api transport types to the transport types used in the database.
   */
  @NonNull Set<tools.simrail.backend.common.journey.JourneyTransportType> toTransportTypes(
    @Nullable Set<JourneyTransportType> types);

  /**
   * Maps the given live data of a journey to the api model.
   */
  @NonNull JourneyLiveData toLiveData(EventBusProto.@NonNull JourneyData data);

  /**
   * Maps the given signal information to the api model.
   */
  @Mapping(target = "id", expression = "java(signal.getName())")
  @Mapping(target = "maxSpeed", source = "maxSpeedKmh")
  @Mapping(target = "distance", source = "distanceMeters")
  @NonNull JourneySignal toSignal(EventBusProto.@NonNull SignalInfo signal);
}
