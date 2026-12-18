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

package tools.simrail.backend.api.journey.vehicle;

import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import tools.simrail.backend.api.configuration.CacheNames;
import tools.simrail.backend.api.error.ResourceNotFoundException;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;
import tools.simrail.backend.api.generated.openapi.model.VehicleSequence;
import tools.simrail.backend.api.journey.data.JourneyRepository;
import tools.simrail.backend.api.railcar.RailcarCatalog;

/**
 * Provides the vehicle compositions of journeys.
 */
@Service
public class VehicleSequenceService {

  private final RailcarCatalog railcarCatalog;
  private final JourneyRepository journeyRepository;
  private final VehicleSequenceApiMapper vehicleSequenceApiMapper;
  private final VehicleSequenceRepository vehicleSequenceRepository;

  @Autowired
  VehicleSequenceService(
    @NonNull RailcarCatalog railcarCatalog,
    @NonNull JourneyRepository journeyRepository,
    @NonNull VehicleSequenceApiMapper vehicleSequenceApiMapper,
    @NonNull VehicleSequenceRepository vehicleSequenceRepository
  ) {
    this.railcarCatalog = railcarCatalog;
    this.journeyRepository = journeyRepository;
    this.vehicleSequenceApiMapper = vehicleSequenceApiMapper;
    this.vehicleSequenceRepository = vehicleSequenceRepository;
  }

  /**
   * Get the vehicle composition of the journey with the given id.
   *
   * @param journeyId the id of the journey.
   * @return the vehicle composition of the journey with the given id.
   * @throws ResourceNotFoundException if the journey or its vehicle composition does not exist.
   */
  @Cacheable(cacheNames = CacheNames.VEHICLE_SEQUENCES, sync = true)
  public @NonNull VehicleSequence getVehicleSequence(@NonNull UUID journeyId) {
    return this.vehicleSequenceRepository.findByJourneyId(journeyId)
      .map(this::withoutUnknownRailcars)
      .map(this.vehicleSequenceApiMapper::toVehicleSequence)
      .orElseThrow(() -> this.journeyRepository.existsById(journeyId)
        ? new ResourceNotFoundException(ErrorCode.VEHICLE_SEQUENCE_NOT_FOUND, "Vehicle sequence of journey", journeyId)
        : new ResourceNotFoundException(ErrorCode.JOURNEY_NOT_FOUND, "Journey", journeyId));
  }

  /**
   * Removes the vehicles whose railcar is unknown from the given sequence, for example because the railcar was removed
   * from the base data after the sequence was collected. The remaining vehicles keep their index.
   *
   * @param sequence the sequence to remove the vehicles with unknown railcars from.
   * @return the given sequence without the vehicles whose railcar is unknown.
   */
  private @NonNull VehicleSequenceData withoutUnknownRailcars(@NonNull VehicleSequenceData sequence) {
    var vehicles = sequence.vehicles().stream()
      .filter(vehicle -> this.railcarCatalog.findById(vehicle.railcarId()).isPresent())
      .toList();
    return new VehicleSequenceData(sequence.journeyId(), sequence.status(), vehicles, sequence.updatedAt());
  }
}
