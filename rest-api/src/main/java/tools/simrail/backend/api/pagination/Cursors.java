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

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jspecify.annotations.NonNull;
import tools.simrail.backend.api.error.InvalidRequestException;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;

/**
 * Encodes and decodes the opaque cursors used for keyset pagination. A cursor holds the values of the sort key of the
 * last item of a page (for example its scheduled time and id); the next page starts after these values.
 */
public final class Cursors {

  private static final String SEPARATOR = "\n";
  private static final Pattern SEPARATOR_PATTERN = Pattern.compile(SEPARATOR);

  private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
  private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

  private Cursors() {
    throw new UnsupportedOperationException();
  }

  /**
   * Encodes the given sort key values into an opaque cursor.
   *
   * @param values the sort key values of the last item of the page, must not contain line breaks.
   * @return the cursor that represents the given values.
   */
  public static @NonNull String encode(@NonNull String... values) {
    var joined = String.join(SEPARATOR, values);
    return ENCODER.encodeToString(joined.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * Decodes the given cursor into its sort key values and parses them using the given parser. Parse failures of the
   * values (illegal arguments, unparseable dates or numbers) are reported as an invalid cursor.
   *
   * @param cursor             the cursor to decode.
   * @param expectedValueCount the number of values the cursor must hold.
   * @param parser             the parser for the sort key values, in the order they were encoded.
   * @param <T>                the type of the parsed sort key.
   * @return the sort key parsed from the values held by the cursor.
   * @throws InvalidRequestException if the cursor is malformed.
   */
  public static <T> @NonNull T decode(
    @NonNull String cursor,
    int expectedValueCount,
    @NonNull Function<List<String>, T> parser
  ) {
    try {
      var joined = new String(DECODER.decode(cursor), StandardCharsets.UTF_8);
      var values = SEPARATOR_PATTERN.split(joined, -1);
      if (values.length == expectedValueCount) {
        return parser.apply(List.of(values));
      }
    } catch (RuntimeException _) {
    }
    throw new InvalidRequestException(ErrorCode.INVALID_CURSOR, "The given cursor is invalid");
  }
}
