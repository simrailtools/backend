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

package tools.simrail.backend.common.point;

import java.util.stream.Stream;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class SearchTextTest {

  static Stream<Arguments> normalizeSource() {
    return Stream.of(
      Arguments.of("Katowice", "katowice"),
      Arguments.of("Łódź Kaliska", "lodz kaliska"),
      Arguments.of("ŁÓDŹ KALISKA", "lodz kaliska"),
      Arguments.of("Bielsko-Biała Główna", "bielsko biala glowna"),
      Arguments.of("  Warszawa Wsch. R.58 ", "warszawa wsch r 58"),
      Arguments.of("Břeclav", "breclav"),
      Arguments.of("--", "")
    );
  }

  @ParameterizedTest
  @MethodSource("normalizeSource")
  void testNormalize(String input, String expected) {
    Assertions.assertThat(SearchText.normalize(input)).isEqualTo(expected);
  }

  @Test
  void testIdenticalTextsAreFullySimilar() {
    var text = SearchText.of("Katowice");
    Assertions.assertThat(text.similarityTo(SearchText.of("katowice"))).isEqualTo(1.0);
  }

  @Test
  void testTypoIsSimilar() {
    var text = SearchText.of("Katowice");
    Assertions.assertThat(text.similarityTo(SearchText.of("katowce")))
      .isGreaterThanOrEqualTo(PointMatch.MIN_SIMILARITY);
  }

  @Test
  void testSimilarityUsesTheBestMatchingWord() {
    var text = SearchText.of("Szczecin Port Centralny");
    Assertions.assertThat(text.similarityTo(SearchText.of("centralna")))
      .isGreaterThanOrEqualTo(PointMatch.MIN_SIMILARITY);
  }

  @Test
  void testUnrelatedTextIsNotSimilar() {
    var text = SearchText.of("Katowice");
    Assertions.assertThat(text.similarityTo(SearchText.of("gdansk"))).isLessThan(PointMatch.MIN_SIMILARITY);
  }
}
