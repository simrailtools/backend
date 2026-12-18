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

package tools.simrail.backend.api;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import tools.simrail.backend.api.support.IntegrationTest;

class ApiInfrastructureIntegrationTest extends IntegrationTest {

  @Test
  void unknownRouteIsNotFound() {
    Assertions.assertThat(this.mvc.get().uri("/sit-unknown/v3"))
      .hasStatus(HttpStatus.NOT_FOUND)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"status": 404, "code": "NOT_FOUND"}
        """);
  }

  @Test
  void unsupportedMethodIsRejected() {
    Assertions.assertThat(this.mvc.delete().uri("/sit-servers/v3"))
      .hasStatus(HttpStatus.METHOD_NOT_ALLOWED)
      .bodyJson()
      .isLenientlyEqualTo("""
        {"code": "INVALID_REQUEST"}
        """);
  }

  @Test
  void routesAllowCrossOriginRequests() {
    var preflight = this.mvc.options()
      .uri("/sit-servers/v3")
      .header(HttpHeaders.ORIGIN, "https://simrail.tools")
      .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET");
    Assertions.assertThat(preflight)
      .hasStatusOk()
      .hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "*");
  }

  @Test
  void documentationAndSpecAreServed() {
    Assertions.assertThat(this.mvc.get().uri("/docs")).hasRedirectedUrl("/docs/index.html");
    Assertions.assertThat(this.mvc.get().uri("/docs/openapi")).hasRedirectedUrl("/docs/sit-api.yaml");
    Assertions.assertThat(this.mvc.get().uri("/docs/index.html")).hasStatusOk();
    Assertions.assertThat(this.mvc.get().uri("/docs/sit-api.yaml"))
      .hasStatusOk()
      .bodyText()
      .startsWith("openapi: 3.1.0");
  }
}
