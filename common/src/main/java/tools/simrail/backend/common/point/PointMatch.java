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

import java.util.Comparator;
import java.util.Optional;
import org.jspecify.annotations.NonNull;

/**
 * A point that matches a search query.
 *
 * @param point      the matching point.
 * @param name       the normalized name of the point.
 * @param kind       how the point name matches the query.
 * @param similarity the trigram similarity of the query to the point name, only relevant for similar matches.
 */
record PointMatch(@NonNull SimRailPoint point, @NonNull SearchText name, @NonNull Kind kind, double similarity) {

  /**
   * The minimum trigram similarity of a query to a point name to count as a similar match.
   */
  static final double MIN_SIMILARITY = 0.5;
  /**
   * Orders the best match first: by kind, then by similarity and finally by the name of the point. Shorter names come
   * first on ties as they are closer to the query (for example {@code Katowice} before {@code Katowice Ligota}).
   */
  static final Comparator<PointMatch> BEST_FIRST = Comparator
    .comparing(PointMatch::kind, Comparator.reverseOrder())
    .thenComparing(Comparator.comparingDouble(PointMatch::similarity).reversed())
    .thenComparingInt(match -> match.name().text().length())
    .thenComparing(match -> match.name().text());

  /**
   * Matches the given query against the name of the given point.
   *
   * @param point the point to match.
   * @param name  the normalized name of the point.
   * @param query the normalized query to match.
   * @return an optional holding the match, empty if the point does not match the query.
   */
  static @NonNull Optional<PointMatch> find(
    @NonNull SimRailPoint point,
    @NonNull SearchText name,
    @NonNull SearchText query
  ) {
    var nameText = name.text();
    var queryText = query.text();
    if (nameText.equals(queryText)) {
      return Optional.of(new PointMatch(point, name, Kind.EXACT, 1));
    }
    if (nameText.startsWith(queryText)) {
      return Optional.of(new PointMatch(point, name, Kind.PREFIX, 1));
    }
    if (nameText.contains(' ' + queryText)) {
      return Optional.of(new PointMatch(point, name, Kind.WORD_PREFIX, 1));
    }
    if (nameText.contains(queryText)) {
      return Optional.of(new PointMatch(point, name, Kind.CONTAINS, 1));
    }

    var similarity = name.similarityTo(query);
    return similarity >= MIN_SIMILARITY
      ? Optional.of(new PointMatch(point, name, Kind.SIMILAR, similarity))
      : Optional.empty();
  }

  /**
   * The kinds of matches, ordered from the weakest to the strongest match.
   */
  enum Kind {

    /**
     * The name is similar to the query (trigram similarity of at least {@link PointMatch#MIN_SIMILARITY}).
     */
    SIMILAR,
    /**
     * The name contains the query.
     */
    CONTAINS,
    /**
     * A word of the name (other than the first one) starts with the query.
     */
    WORD_PREFIX,
    /**
     * The name starts with the query.
     */
    PREFIX,
    /**
     * The name is equal to the query.
     */
    EXACT,
  }
}
