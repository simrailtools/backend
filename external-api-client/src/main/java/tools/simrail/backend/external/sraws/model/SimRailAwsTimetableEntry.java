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

package tools.simrail.backend.external.sraws.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;

/**
 * A single entry in a timetable of a scheduled train run. The times are given in the time zone of the server.
 *
 * @param trainType            the type of the associated train at this point.
 * @param trainNumber          the train number of the train at this point.
 * @param pointId              the id of the point where this timetable entry takes place.
 * @param pointName            the name of the point where this timetable entry takes place.
 * @param prettyPointName      a pretty version of the point name to be displayed to a person.
 * @param dispatchingPoint     the name of the point that is dispatching the point, null if not dispatched.
 * @param radioChannels        the radio channels at the point: blank if not set, single or comma-separated list.
 * @param pointMileage         the mileage along the line where the point of this entry is located.
 * @param arrivalTime          the scheduled arrival time at the point, null for the first point.
 * @param departureTime        the scheduled departure time at the point, null for the last point.
 * @param stopType             the type of stop that the associated train has at this point.
 * @param stopTrack            the track of the platform where the train stops, might be present for stops of type PH.
 * @param stopPlatform         the platform (roman notation) where the train stops, only for stops of type PH.
 * @param stationCategory      the category of the station from A (very big) to E (small), only present for PH stops.
 * @param departureLine        the line onto which the train is scheduled to depart.
 * @param trainMaxAllowedSpeed the speed that the train is allowed to drive at the point, dividable by ten.
 */
public record SimRailAwsTimetableEntry(
  @JsonProperty("trainType") String trainType,
  @JsonProperty("displayedTrainNumber") String trainNumber,
  @JsonProperty("pointId") String pointId,
  @JsonProperty("nameOfPoint") String pointName,
  @JsonProperty("nameForPerson") String prettyPointName,
  @JsonProperty("supervisedBy") @Nullable String dispatchingPoint,
  @JsonProperty("radioChanels") @Nullable String radioChannels,
  @JsonProperty("mileage") double pointMileage,
  @JsonProperty("arrivalTime")
  @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss")
  @Nullable LocalDateTime arrivalTime,
  @JsonProperty("departureTime")
  @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss")
  @Nullable LocalDateTime departureTime,
  @JsonProperty("stopType") StopType stopType,
  @JsonProperty("track") @Nullable Integer stopTrack,
  @JsonProperty("platform") @Nullable String stopPlatform,
  @JsonProperty("stationCategory") @Nullable String stationCategory,
  @JsonProperty("line") int departureLine,
  @JsonProperty("maxSpeed") int trainMaxAllowedSpeed
) {

  /**
   * An enumeration of the possible stop types at a point.
   */
  public enum StopType {

    /**
     * The train has no scheduled stop at the point.
     */
    @JsonProperty("NoStopOver")
    NONE,
    /**
     * The train has a technical stop at the point.
     */
    @JsonProperty("NoncommercialStop")
    PT,
    /**
     * The train has a stop to let passengers enter/exit at the point.
     */
    @JsonProperty("CommercialStop")
    PH,
  }
}
