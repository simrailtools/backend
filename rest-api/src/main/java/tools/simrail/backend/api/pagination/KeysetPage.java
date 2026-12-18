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

package tools.simrail.backend.api.pagination;

import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * A page of items of a keyset paginated query.
 *
 * @param items      the items of the page.
 * @param nextCursor the cursor pointing to the next page, {@code null} if there are no more items.
 * @param <T>        the type of the items.
 */
public record KeysetPage<T>(@NonNull List<T> items, @Nullable String nextCursor) {

  /**
   * Creates a page from the items fetched for it. Queries fetch one item more than the limit (see
   * {@link #fetchSize(int)}), the presence of that extra item indicates that there is a next page.
   *
   * @param fetchedItems the items fetched for the page, at most one more than the limit.
   * @param limit        the maximum number of items on the page.
   * @param cursorOfItem a function that creates the cursor pointing after the given item.
   * @param <T>          the type of the items.
   * @return a page holding the fetched items up to the limit.
   */
  public static <T> @NonNull KeysetPage<T> of(
    @NonNull List<T> fetchedItems,
    int limit,
    @NonNull Function<T, String> cursorOfItem
  ) {
    if (fetchedItems.size() <= limit) {
      return new KeysetPage<>(fetchedItems, null);
    }

    var items = fetchedItems.subList(0, limit);
    return new KeysetPage<>(items, cursorOfItem.apply(items.getLast()));
  }

  /**
   * Get the number of items to fetch for a page with the given limit.
   *
   * @param limit the maximum number of items on the page.
   * @return the number of items to fetch for the page.
   */
  public static int fetchSize(int limit) {
    return limit + 1;
  }

  /**
   * Converts the items of this page using the given mapper, keeping the cursor of the next page.
   *
   * @param mapper the mapper to apply to each item.
   * @param <R>    the type of the mapped items.
   * @return a new page holding the mapped items.
   */
  public <R> @NonNull KeysetPage<R> map(@NonNull Function<T, R> mapper) {
    var mappedItems = this.items.stream().map(mapper).toList();
    return new KeysetPage<>(mappedItems, this.nextCursor);
  }
}
