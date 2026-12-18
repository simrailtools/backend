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

package tools.simrail.backend.external.sraws;

import java.util.List;
import org.jspecify.annotations.NonNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import tools.simrail.backend.external.sraws.model.SimRailAwsTrainRun;

/**
 * Client for the SimRail aws api, which provides the server time information and the timetables of the servers.
 */
@HttpExchange("/api")
public interface SimRailAwsApiClient {

  /**
   * Get the timezone offset hours of the server with the given code.
   *
   * @param serverCode the code of the server to get the offset of.
   * @return the timezone offset hours of the requested server.
   */
  @GetExchange("/getTimeZone")
  int getServerTimeOffset(@RequestParam("serverCode") @NonNull String serverCode);

  /**
   * Get the server time in milliseconds since the epoch. The raw response is returned as the date header of the
   * response is needed to calculate the offset of the server time to the real time.
   *
   * @param serverCode the code of the server to get the time of.
   * @return the response holding the time of the requested server in millis since the epoch, -1 if the server is down.
   */
  @NonNull
  @GetExchange("/getTime")
  ResponseEntity<String> getServerTimeMillis(@RequestParam("serverCode") @NonNull String serverCode);

  /**
   * Get all current and future scheduled train runs of a specific server.
   *
   * @param serverCode the code of the server to get the train runs of.
   * @return all current and future train runs of the specified server.
   */
  @NonNull
  @GetExchange("/getAllTimetables")
  List<SimRailAwsTrainRun> getTrainRuns(@RequestParam("serverCode") @NonNull String serverCode);

  /**
   * Get the train runs (currently only returns the most recent one) of the train with the specified number.
   *
   * @param serverCode  the code of the server to get the train runs on.
   * @param trainNumber the number of the train to get the runs of.
   * @return the train runs of the given train on the given server.
   */
  @NonNull
  @GetExchange("/getAllTimetables")
  List<SimRailAwsTrainRun> getTrainRuns(
    @RequestParam("serverCode") @NonNull String serverCode,
    @RequestParam("train") @NonNull String trainNumber);
}
