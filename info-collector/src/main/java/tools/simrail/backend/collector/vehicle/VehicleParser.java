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

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.simrail.backend.common.railcar.RailcarProvider;
import tools.simrail.backend.common.util.StringUtils;
import tools.simrail.backend.common.vehicle.JourneyVehicle;
import tools.simrail.backend.common.vehicle.JourneyVehicleLoad;

/**
 * Parses the vehicle strings of the upstream train data. A vehicle string is either just the api id of the railcar, or
 * multiple parts separated by a colon, where the last part holds the load weight and optionally the load type:
 * <ul>
 *   <li>{@code Dragon2/ET25-002}: just the railcar.
 *   <li>{@code 408S/408S:P:50}: railcar, brake regime P, 50 tons loaded.
 *   <li>{@code 441V/441V_31516635283-3:P:43@Coal}: railcar, brake regime P, 43 tons of coal loaded.
 * </ul>
 */
final class VehicleParser {

  private static final Logger LOGGER = LoggerFactory.getLogger(VehicleParser.class);

  private final RailcarProvider railcarProvider;

  VehicleParser(@NonNull RailcarProvider railcarProvider) {
    this.railcarProvider = railcarProvider;
  }

  /**
   * Splits the given vehicle string into its parts. Works around an upstream issue where the brake regime and the load
   * are merged into one part (for example {@code 629Z/434Z_31514553133-5:G39@RandomContainer2x20}). Locomotives can
   * have an empty load part ({@code 4E/EU07-193:G:}), therefore the merged part must start with a known brake regime
   * that is directly followed by a digit.
   *
   * @param vehicleString the vehicle string to split.
   * @return the parts of the given vehicle string.
   */
  private static String @NonNull [] splitParts(@NonNull String vehicleString) {
    var parts = vehicleString.split(":");
    if (parts.length == 2 && hasMergedBrakeRegimeAndLoad(parts[1])) {
      var brakeRegimeAndLoad = parts[1];
      return new String[]{parts[0], brakeRegimeAndLoad.substring(0, 1), brakeRegimeAndLoad.substring(1)};
    }

    return parts;
  }

  /**
   * Checks if the given part consists of a known brake regime that is directly followed by the load.
   *
   * @param part the part of the vehicle string to check.
   * @return true if the given part is a merged brake regime and load part, false otherwise.
   */
  private static boolean hasMergedBrakeRegimeAndLoad(@NonNull String part) {
    if (part.length() < 2) {
      return false;
    }

    var brakeRegime = part.charAt(0);
    var isBrakeRegime = brakeRegime == 'P' || brakeRegime == 'G' || brakeRegime == 'R';
    return isBrakeRegime && Character.isDigit(part.charAt(1));
  }

  /**
   * Parses the given vehicle strings. Vehicles whose railcar is unknown are skipped, but keep their index.
   *
   * @param vehicleStrings the vehicle strings of a train, in order.
   * @return the parsed vehicles, ordered by their index in the sequence.
   */
  @NonNull List<JourneyVehicle> parseVehicles(@NonNull List<String> vehicleStrings) {
    var vehicles = new ArrayList<JourneyVehicle>(vehicleStrings.size());
    for (var index = 0; index < vehicleStrings.size(); index++) {
      var vehicle = this.parseVehicle(index, vehicleStrings.get(index));
      if (vehicle != null) {
        vehicles.add(vehicle);
      }
    }

    return vehicles;
  }

  /**
   * Parses the given vehicle string.
   *
   * @param index         the index of the vehicle in the sequence.
   * @param vehicleString the vehicle string to parse.
   * @return the parsed vehicle, null if the railcar of the vehicle is unknown.
   */
  private @Nullable JourneyVehicle parseVehicle(int index, @NonNull String vehicleString) {
    var parts = splitParts(vehicleString);
    var railcar = this.railcarProvider.findRailcarByApiId(parts[0]).orElse(null);
    if (railcar == null) {
      LOGGER.warn("Found vehicle with no associated railcar: {}", parts[0]);
      return null;
    }

    if (parts.length != 3) {
      return new JourneyVehicle(index, railcar.id(), null, null);
    }

    var loadInfo = parts[2].split("@");
    var loadWeight = StringUtils.parseIntSafe(loadInfo[0]);
    var load = loadInfo.length == 2 ? JourneyVehicleLoad.mapApiLoadType(loadInfo[1]) : null;
    return new JourneyVehicle(index, railcar.id(), loadWeight, load);
  }
}
