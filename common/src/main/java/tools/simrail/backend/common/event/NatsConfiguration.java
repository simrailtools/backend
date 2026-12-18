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

package tools.simrail.backend.common.event;

import io.nats.client.Connection;
import io.nats.client.ConnectionListener;
import io.nats.client.Nats;
import io.nats.client.Options;
import java.io.IOException;
import java.time.Duration;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures the connection to the NATS server.
 */
@Configuration(proxyBeanMethods = false)
public final class NatsConfiguration {

  /**
   * Opens the connection to the NATS server. The connection reconnects infinitely if it gets lost.
   *
   * @param natsUrl            the url of the NATS server to connect to.
   * @param connectionListener the listener for connection events, if one is registered.
   * @return the connection to the NATS server.
   * @throws IOException          if the connection to the server cannot be established.
   * @throws InterruptedException if the thread is interrupted while connecting.
   */
  @Bean(destroyMethod = "close")
  public @NonNull Connection natsConnection(
    @NonNull @Value("${sit.nats.url}") String natsUrl,
    @NonNull ObjectProvider<ConnectionListener> connectionListener
  ) throws IOException, InterruptedException {
    var options = Options.builder()
      .server(natsUrl)
      .maxReconnects(-1) // just try until we shut down
      .reconnectWait(Duration.ofSeconds(1))
      .connectionTimeout(Duration.ofSeconds(5))
      .noEcho()
      .reportNoResponders()
      .useTimeoutException()
      .supportUTF8Subjects()
      .useDispatcherWithExecutor()
      .discardMessagesWhenOutgoingQueueFull()
      .connectionListener(connectionListener.getIfAvailable())
      .build();
    return Nats.connectReconnectOnConnect(options);
  }
}
