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

package tools.simrail.backend.collector.support;

import java.util.Map;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestContainerConfiguration {

  private static final int NATS_PORT = 4222;
  private static final int VALKEY_PORT = 6379;

  @Bean
  @ServiceConnection
  PostgreSQLContainer postgresContainer() {
    return new PostgreSQLContainer(DockerImageName.parse("postgres:19-trixie"))
      .withTmpFs(Map.of("/var/lib/postgresql", "rw"))
      .withCommand("postgres", "-c", "fsync=off", "-c", "synchronous_commit=off", "-c", "full_page_writes=off");
  }

  @Bean
  GenericContainer<?> valkeyContainer() {
    return new GenericContainer<>(DockerImageName.parse("valkey/valkey:9-trixie"))
      .withExposedPorts(VALKEY_PORT)
      .withCommand("valkey-server", "--save", "", "--appendonly", "no")
      .waitingFor(Wait.forLogMessage(".*Ready to accept connections.*", 1));
  }

  @Bean
  GenericContainer<?> natsContainer() {
    return new GenericContainer<>(DockerImageName.parse("nats:2-scratch"))
      .withExposedPorts(NATS_PORT)
      .waitingFor(Wait.forLogMessage(".*Server is ready.*", 1));
  }

  @Bean
  DynamicPropertyRegistrar liveDataProperties(GenericContainer<?> valkeyContainer, GenericContainer<?> natsContainer) {
    return registry -> {
      registry.add("sit.nats.url", () -> "nats://%s:%d".formatted(
        natsContainer.getHost(),
        natsContainer.getMappedPort(NATS_PORT)));
      registry.add("spring.data.redis.url", () -> "redis://%s:%d".formatted(
        valkeyContainer.getHost(),
        valkeyContainer.getMappedPort(VALKEY_PORT)));
    };
  }
}
