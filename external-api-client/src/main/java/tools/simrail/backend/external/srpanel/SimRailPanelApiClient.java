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

package tools.simrail.backend.external.srpanel;

import java.util.List;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import tools.simrail.backend.external.srpanel.model.SimRailPanelDispatchPost;
import tools.simrail.backend.external.srpanel.model.SimRailPanelResponseWrapper;
import tools.simrail.backend.external.srpanel.model.SimRailPanelServer;
import tools.simrail.backend.external.srpanel.model.SimRailPanelTrain;
import tools.simrail.backend.external.srpanel.model.SimRailPanelTrainPosition;
import tools.simrail.backend.external.srpanel.model.SimRailPanelUserInfo;

/**
 * Client for the public SimRail panel api, which provides the live data of the official servers. The endpoints that
 * accept an etag answer with {@code 304 Not Modified} and an empty body if the data did not change since the response
 * that returned the given etag.
 */
@HttpExchange(accept = "application/json")
public interface SimRailPanelApiClient {

  /**
   * Lists all official SimRail servers (not depending on the state [offline or online]).
   *
   * @return all official SimRail servers.
   */
  @NonNull
  @GetExchange("/servers-open")
  SimRailPanelResponseWrapper<SimRailPanelServer> getServers();

  /**
   * Lists all trains that are currently active on the specified server.
   *
   * @param serverCode the code of the servers to retrieve the trains of.
   * @param etag       optional etag to skip body transmission if the content didn't change.
   * @return the trains that are currently active on the server with the given code.
   */
  @NonNull
  @GetExchange("/trains-open")
  ResponseEntity<SimRailPanelResponseWrapper<SimRailPanelTrain>> getTrains(
    @RequestParam("serverCode") @NonNull String serverCode,
    @RequestHeader(name = "If-None-Match", required = false) @Nullable String etag);

  /**
   * Get the current positions of the trains that are active on the specified server.
   *
   * @param serverCode the code of the servers to retrieve the train positions of.
   * @param etag       optional etag to skip body transmission if the content didn't change.
   * @return the positions of the trains that are currently active on the server with the given code.
   */
  @NonNull
  @GetExchange("/train-positions-open")
  ResponseEntity<SimRailPanelResponseWrapper<SimRailPanelTrainPosition>> getTrainPositions(
    @RequestParam("serverCode") @NonNull String serverCode,
    @RequestHeader(name = "If-None-Match", required = false) @Nullable String etag);

  /**
   * Lists the dispatch posts that are available on the specified server.
   *
   * @param serverCode the code of the server to retrieve the dispatch posts of.
   * @param etag       optional etag to skip body transmission if the content didn't change.
   * @return the dispatch posts that are available on the server with the given code.
   */
  @NonNull
  @GetExchange("/stations-open")
  ResponseEntity<SimRailPanelResponseWrapper<SimRailPanelDispatchPost>> getDispatchPosts(
    @RequestParam("serverCode") @NonNull String serverCode,
    @RequestHeader(name = "If-None-Match", required = false) @Nullable String etag);

  /**
   * Get the current SimRail information about one or more users.
   *
   * @param userIds the steam ids of the users to get the current state information of.
   * @return the current SimRail state information of the requested users.
   */
  @NonNull
  @GetExchange("/users-open/{userIds}?force=true")
  SimRailPanelResponseWrapper<SimRailPanelUserInfo> getUserInfo(@PathVariable("userIds") @NonNull List<String> userIds);
}
