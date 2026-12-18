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

package tools.simrail.backend.external.support;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.wiremock.spring.ConfigureWireMock;
import org.wiremock.spring.EnableWireMock;
import org.wiremock.spring.InjectWireMock;
import org.wiremock.spring.WireMockConfigurationCustomizer;

@SpringBootTest(
  classes = ExternalApiClientTestApplication.class,
  properties = {
    "spring.config.import=classpath:external-api-clients.yaml",
    "sit.steam.api-key=test-steam-key",
    "sit.playerdb.user-agent=SimRailInformationTools Backend (Test)",
  })
@EnableWireMock(@ConfigureWireMock(
  name = ExternalApiClientTest.UPSTREAM_MOCK,
  configurationCustomizers = ExternalApiClientTest.GzipDisabledCustomizer.class,
  baseUrlProperties = {
    "spring.http.serviceclient.simrail-panel.base-url",
    "spring.http.serviceclient.simrail-aws.base-url",
    "spring.http.serviceclient.simrail-aws-content.base-url",
    "spring.http.serviceclient.steam.base-url",
    "spring.http.serviceclient.playerdb.base-url",
    "spring.http.serviceclient.brouter.base-url",
    "spring.http.serviceclient.simkol.base-url",
  }))
public abstract class ExternalApiClientTest {

  public static final String UPSTREAM_MOCK = "upstream";

  @InjectWireMock(UPSTREAM_MOCK)
  protected WireMockServer upstream;

  /**
   * Reads the fixture file with the given path from the {@code fixtures} directory on the test classpath.
   */
  protected static String fixture(String path) {
    try {
      return new ClassPathResource("fixtures/" + path).getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  public static final class GzipDisabledCustomizer implements WireMockConfigurationCustomizer {

    @Override
    public void customize(@NonNull WireMockConfiguration configuration, @NonNull ConfigureWireMock options) {
      configuration.gzipDisabled(true);
    }
  }
}
