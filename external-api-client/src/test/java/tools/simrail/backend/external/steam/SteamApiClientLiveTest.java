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

package tools.simrail.backend.external.steam;

import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import tools.simrail.backend.external.support.LiveApiClientTest;

@EnabledIfEnvironmentVariable(named = "TEST_STEAM_API_KEY", matches = ".+")
class SteamApiClientLiveTest extends LiveApiClientTest {

  @Autowired
  private SteamApiClient client;

  @Test
  void playerSummaries() {
    var players = this.client.getPlayerSummaries(List.of("76561198342066455")).response().players();
    Assertions.assertThat(players).singleElement().satisfies(player -> {
      Assertions.assertThat(player.id()).isEqualTo("76561198342066455");
      Assertions.assertThat(player.displayName()).isNotNull();
    });
  }

  @Test
  void userStats() {
    var stats = this.client.getUserStats("1422130", "76561198342066455").stats();
    Assertions.assertThat(stats.userId()).isEqualTo("76561198342066455");
    Assertions.assertThat(stats.stats()).isNotEmpty()
      .allSatisfy(statistic -> Assertions.assertThat(statistic.name()).isNotNull());
    Assertions.assertThat(stats.achievements()).isNotEmpty()
      .allSatisfy(achievement -> Assertions.assertThat(achievement.name()).isNotNull());
  }

  @Test
  void globalAchievementProgress() {
    var achievements = this.client.getGlobalAchievementProgress("1422130").response().achievements();
    Assertions.assertThat(achievements).isNotEmpty().allSatisfy(achievement -> {
      Assertions.assertThat(achievement.achievementName()).isNotNull();
      Assertions.assertThat(achievement.percentage()).isGreaterThan(0.0).isLessThanOrEqualTo(100.0);
    });
  }
}
