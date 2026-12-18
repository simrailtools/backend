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

package tools.simrail.backend.external.steam.wrapper;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import tools.simrail.backend.external.steam.model.SteamAchievementPercentage;

/**
 * Holds the wrappers that are put around the actual response data in the global achievements endpoint.
 */
public final class SteamAchievementPercentageWrapper {

  private SteamAchievementPercentageWrapper() {
    throw new UnsupportedOperationException();
  }

  /**
   * Root level response object.
   *
   * @param response the nested response data.
   */
  public record Root(@JsonProperty("achievementpercentages") NestL1 response) {

  }

  /**
   * Second level response wrapper.
   *
   * @param achievements the global completion percentages of the achievements.
   */
  public record NestL1(@JsonProperty("achievements") List<SteamAchievementPercentage> achievements) {

  }
}
