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

import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.simrail.backend.api.error.InvalidRequestException;

/**
 * Cursor for routes that are paginated by the id of their items.
 */
public final class IdCursor {

  private IdCursor() {
    throw new UnsupportedOperationException();
  }

  /**
   * Creates the cursor pointing after the item with the given id.
   *
   * @param id the id of the last item of a page.
   * @return the cursor pointing after the item with the given id.
   */
  public static @NonNull String encode(@NonNull UUID id) {
    return Cursors.encode(id.toString());
  }

  /**
   * Decodes the given cursor into the id of the last item of the previous page.
   *
   * @param cursor the cursor to decode, {@code null} for the first page.
   * @return the id of the last item of the previous page, {@code null} if the first page is requested.
   * @throws InvalidRequestException if the given cursor is invalid.
   */
  public static @Nullable UUID decode(@Nullable String cursor) {
    if (cursor == null) {
      return null;
    }
    return Cursors.decode(cursor, 1, values -> UUID.fromString(values.getFirst()));
  }
}
