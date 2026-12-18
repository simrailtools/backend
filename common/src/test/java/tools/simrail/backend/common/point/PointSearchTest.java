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

import java.io.IOException;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

class PointSearchTest {

  private static PointSearch pointSearch;

  @BeforeAll
  static void setUp() throws IOException {
    var pointProvider = new SimRailPointProvider(JsonMapper.shared(), new ClassPathResource("data/points.json"));
    pointSearch = new PointSearch(pointProvider);
  }

  private static List<String> searchNames(String query, List<String> countries, int limit) {
    return pointSearch.search(query, countries, limit).stream().map(SimRailPoint::name).toList();
  }

  @Test
  void testExactMatchComesBeforePrefixMatches() {
    var names = searchNames("katowice", List.of(), 5);
    Assertions.assertThat(names).hasSize(5).first().isEqualTo("Katowice");
    Assertions.assertThat(names.subList(1, 5)).allMatch(name -> name.startsWith("Katowice "));
  }

  @Test
  void testRankingIsPrefixThenWordPrefixThenContains() {
    var names = searchNames("gora", List.of(), 6);
    Assertions.assertThat(names).containsExactly(
      "Górażdże", // prefix, shorter names first
      "Góra Kalwaria",
      "Góra Włodowska",
      "Twarda Góra", // word prefix
      "Jelenia Góra",
      "Twardogóra"); // contains
  }

  @Test
  void testCaseDiacriticsAndPunctuationAreIgnored() {
    Assertions.assertThat(searchNames("LODZ-FABRYCZNA", List.of(), 1)).containsExactly("Łódź Fabryczna");
    Assertions.assertThat(searchNames("bielsko biala", List.of(), 1)).containsExactly("Bielsko-Biała Główna");
  }

  @Test
  void testMultiWordPrefixIsOrderedByName() {
    var names = searchNames("warszawa wsch", List.of(), 2);
    Assertions.assertThat(names).containsExactly("Warszawa Wschodnia", "Warszawa Wschodnia Towarowa");
  }

  @Test
  void testTypoFindsSimilarName() {
    Assertions.assertThat(searchNames("katowce", List.of(), 1)).containsExactly("Katowice");
  }

  @Test
  void testSimilarMatchesComeAfterTextMatches() {
    var names = searchNames("centralna", List.of(), 10);
    Assertions.assertThat(names).startsWith("Warszawa Centralna", "Szczecin Port Centralny");
  }

  @Test
  void testCountryFilter() {
    Assertions.assertThat(searchNames("wien", List.of("AUT"), 10))
      .containsExactly("Wien Meidling", "Wien Westbahnhof", "Wien Hauptbahnhof");
    Assertions.assertThat(pointSearch.search("wien", List.of("POL"), 10))
      .isNotEmpty()
      .extracting(SimRailPoint::country)
      .containsOnly("POL");
  }

  @Test
  void testNullCountriesSearchesAllCountries() {
    Assertions.assertThat(pointSearch.search("breclav", null, 1))
      .extracting(SimRailPoint::name)
      .containsExactly("Břeclav");
  }

  @Test
  void testLimitIsApplied() {
    Assertions.assertThat(searchNames("warszawa", List.of(), 3)).hasSize(3);
  }

  @Test
  void testQueryWithoutLettersOrDigitsFindsNothing() {
    Assertions.assertThat(searchNames(" .- ", List.of(), 10)).isEmpty();
  }

  @Test
  void testUnrelatedQueryFindsNothing() {
    Assertions.assertThat(searchNames("qqqqqq", List.of(), 10)).isEmpty();
  }
}
