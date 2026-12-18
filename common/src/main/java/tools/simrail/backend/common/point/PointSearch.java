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

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Searches points by their name. Case, diacritics and punctuation are ignored. The results are ranked: exact matches
 * first, then names starting with the query, names with a word starting with the query, names containing the query and
 * finally names that are similar to the query (trigram similarity, to tolerate typos). Ties are ordered by name,
 * shorter names first.
 */
@Component
public final class PointSearch {

  // computed on first use, the collector never searches points
  private final LazyConstant<List<SearchablePoint>> searchablePoints;

  @Autowired
  PointSearch(@NonNull SimRailPointProvider pointProvider) {
    this.searchablePoints = LazyConstant.of(() -> pointProvider.getPoints().stream()
      .map(point -> new SearchablePoint(point, SearchText.of(point.name())))
      .toList());
  }

  /**
   * Searches the points whose name matches the given query, the best match first.
   *
   * @param query     the search query.
   * @param countries the countries (ISO 3166-1 alpha-3) in which the points must be located, null or empty for all.
   * @param limit     the maximum number of points to return.
   * @return the points matching the given query, the best match first.
   */
  public @NonNull List<SimRailPoint> search(@NonNull String query, @Nullable Collection<String> countries, int limit) {
    var searchQuery = SearchText.of(query);
    if (searchQuery.isEmpty()) {
      return List.of();
    }

    return this.searchablePoints.get().stream()
      .filter(searchable -> countries == null
        || countries.isEmpty()
        || countries.contains(searchable.point().country()))
      .map(searchable -> PointMatch.find(searchable.point(), searchable.name(), searchQuery))
      .flatMap(Optional::stream)
      .sorted(PointMatch.BEST_FIRST)
      .limit(limit)
      .map(PointMatch::point)
      .toList();
  }

  /**
   * A point together with its normalized name.
   *
   * @param point the point.
   * @param name  the normalized name of the point.
   */
  private record SearchablePoint(@NonNull SimRailPoint point, @NonNull SearchText name) {

  }
}
