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

package tools.simrail.backend.external.simkol;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.simrail.backend.external.support.LiveApiClientTest;

class SimKolApiClientLiveTest extends LiveApiClientTest {

  @Autowired
  private SimKolApiClient client;

  @Test
  void speedLimits() {
    Assertions.assertThat(this.client.getSpeedLimits()).isNotEmpty().allSatisfy(speedLimit -> {
      Assertions.assertThat(speedLimit.direction()).isIn("P", "N");
      Assertions.assertThat(speedLimit.speedLimit()).isBetween(0, 200);
      Assertions.assertThat(speedLimit.speedLimit() % 10).isZero();
      Assertions.assertThat(speedLimit.axisStart()).isNotNull();
      Assertions.assertThat(speedLimit.axisEnd()).isNotNull();
      Assertions.assertThat(speedLimit.lineNumber()).isNotNull();
    });
  }
}
