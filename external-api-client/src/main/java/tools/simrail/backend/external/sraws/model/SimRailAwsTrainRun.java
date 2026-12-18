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

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A single scheduled train run.
 *
 * @param runId                    the unique identifier of this specific train run.
 * @param trainDisplayName         the type identifier of the train.
 * @param trainNumber              the number of the train within Poland.
 * @param trainNumberInternational the international train number, currently not in use.
 * @param continuationTrainNumber  the number of the train that this train continues as.
 * @param length                   the length of the train (in meters), not very precise.
 * @param weight                   the weight of the train (in tons), not very precise.
 * @param tractionUnitName         the name of the traction unit, this is not the full api identifier of the unit.
 * @param timetable                the timetable of this train run.
 */
public record SimRailAwsTrainRun(
  @JsonProperty("runId") UUID runId,
  @JsonProperty("trainName") String trainDisplayName,
  @JsonProperty("trainNoLocal") String trainNumber,
  @JsonProperty("trainNoInternational") @Nullable String trainNumberInternational,
  @JsonProperty("continuesAs") @Nullable String continuationTrainNumber,
  @JsonProperty("trainLength") int length,
  @JsonProperty("trainWeight") int weight,
  @JsonProperty("locoType") @Nullable String tractionUnitName,
  @JsonProperty("timetable") List<SimRailAwsTimetableEntry> timetable
) {

}
