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

package tools.simrail.backend.external.steam.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import org.jspecify.annotations.NonNull;

/**
 * The stats of a user in a game.
 *
 * @param userId       the steam id of the user to whom the stats belong.
 * @param gameName     the name of the requested game.
 * @param stats        the stats of the user in the requested game.
 * @param achievements the achievements of the user in the requested game.
 */
public record SteamUserStats(
  @JsonProperty("steamID") String userId,
  @JsonProperty("gameName") String gameName,
  @JsonProperty("stats") List<Stat> stats,
  @JsonProperty("achievements") List<Achievement> achievements
) {

  /**
   * A statistic about the requested player in the requested game.
   *
   * @param name  the name of the statistic.
   * @param value the value of the statistic.
   */
  public record Stat(@JsonProperty("name") String name, @JsonProperty("value") int value) {

  }

  /**
   * An achievement that can be achieved in a game.
   *
   * @param name     the name of the achievement.
   * @param achieved if the achievement was achieved by the user.
   */
  public record Achievement(String name, boolean achieved) {

    /**
     * Creates an achievement from the api representation, which encodes the achieved state as a number.
     *
     * @param name     the name of the achievement.
     * @param achieved the achieved state, {@code 1} if achieved, {@code 0} otherwise.
     * @return the achievement created from the given api values.
     */
    @JsonCreator
    public static @NonNull Achievement fromApi(
      @JsonProperty("name") String name,
      @JsonProperty("achieved") int achieved
    ) {
      return new Achievement(name, achieved == 1);
    }
  }
}
