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

package tools.simrail.backend.collector.server;

import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.concurrent.StructuredTaskScope;
import java.util.function.Consumer;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientException;

/**
 * Runs a collection task for multiple servers in parallel, using one virtual thread per server. The servers are
 * isolated from each other: a failing or slow server is logged, but does not cancel the tasks of the other servers.
 */
public final class PerServerTaskRunner {

  private static final Logger LOGGER = LoggerFactory.getLogger(PerServerTaskRunner.class);

  private PerServerTaskRunner() {
    throw new UnsupportedOperationException();
  }

  /**
   * Executes the given task once for each of the given servers and waits until all tasks completed. Tasks that are
   * still running after the given timeout are canceled (interrupted).
   *
   * @param taskName the name of the task, used for the thread names and log messages.
   * @param servers  the servers to execute the task for.
   * @param timeout  the maximum time to wait for all tasks to complete.
   * @param task     the task to execute for each server.
   * @throws InterruptedException if the calling thread is interrupted while waiting for the tasks.
   */
  public static void runForEachServer(
    @NonNull String taskName,
    @NonNull Collection<SimRailServerDescriptor> servers,
    @NonNull Duration timeout,
    @NonNull Consumer<SimRailServerDescriptor> task
  ) throws InterruptedException {
    var joiner = StructuredTaskScope.Joiner.<Void>allUntil(_ -> false);
    try (var scope = StructuredTaskScope.open(joiner, config -> config.withName(taskName).withTimeout(timeout))) {
      var subtasksByServer = new LinkedHashMap<SimRailServerDescriptor, StructuredTaskScope.Subtask<Void>>();
      for (var server : servers) {
        var subtask = scope.fork(() -> task.accept(server));
        subtasksByServer.put(server, subtask);
      }

      scope.join();
      subtasksByServer.forEach((server, subtask) -> {
        switch (subtask.state()) {
          case SUCCESS -> {
            // nothing to report
          }
          case FAILED -> {
            var exception = subtask.exception();
            if (exception instanceof RestClientException) {
              LOGGER.warn(
                "{} failed for server {} due to upstream error: {}",
                taskName, server.code(), exception.toString());
            } else {
              LOGGER.error("{} failed for server {}", taskName, server.code(), exception);
            }
          }
          case UNAVAILABLE -> LOGGER.warn(
            "{} did not complete within {} for server {}",
            taskName, timeout, server.code());
        }
      });
    }
  }
}
