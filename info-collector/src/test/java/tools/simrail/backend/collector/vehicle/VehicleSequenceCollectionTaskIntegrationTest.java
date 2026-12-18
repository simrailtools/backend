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

package tools.simrail.backend.collector.vehicle;

import java.util.List;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.simrail.backend.collector.journey.timetable.TimetableIngestionTask;
import tools.simrail.backend.collector.support.CollectorIntegrationTest;
import tools.simrail.backend.collector.support.SimRailStubs;
import tools.simrail.backend.common.journey.JourneyIds;
import tools.simrail.backend.common.vehicle.JourneyVehicle;
import tools.simrail.backend.common.vehicle.JourneyVehicleStatus;
import tools.simrail.backend.database.generated.jooq.Tables;

class VehicleSequenceCollectionTaskIntegrationTest extends CollectorIntegrationTest {

  private static final UUID RUN_ID = UUID.fromString("02c47da8-726d-4dba-a3a7-de434446b291");
  private static final UUID RAILCAR_ID = UUID.fromString("c45d7200-5d13-4ef6-8ae7-41af95f83880");

  @Autowired
  private TimetableIngestionTask ingestionTask;
  @Autowired
  private VehicleSequenceCollectionTask vehicleCollectionTask;

  @Test
  void confirmsTheVehicleSequenceOfActiveJourneys() {
    var server = this.createServer();
    SimRailStubs.stubTimetable(this.simrailMock, SimRailStubs.readResource("fixtures/timetable.json"));
    this.ingestionTask.ingestForServer(server);

    var vehicles = List.of("Impuls/36wed-001", "Unknown/Railcar", "Impuls/36wed-001:G39");
    var train = new SimRailStubs.TestTrain("train-1", RUN_ID, 48.0, 15.0, null, vehicles);
    SimRailStubs.stubTrains(this.simrailMock, List.of(train));
    this.vehicleCollectionTask.collectForServer(server);

    var sequence = this.dsl.selectFrom(Tables.JOURNEY_VEHICLE_SEQUENCE)
      .where(Tables.JOURNEY_VEHICLE_SEQUENCE.JOURNEY_ID.eq(JourneyIds.journeyId(server.id(), RUN_ID)))
      .fetchSingle();
    Assertions.assertThat(sequence.getStatus()).isEqualTo(JourneyVehicleStatus.REAL);
    Assertions.assertThat(sequence.getVehicles()).containsExactly(
      new JourneyVehicle(0, RAILCAR_ID, null, null),
      new JourneyVehicle(2, RAILCAR_ID, 39, null));
    Assertions.assertThat(sequence.getRailcarIds()).containsExactly(RAILCAR_ID);
  }
}
