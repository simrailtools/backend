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

package tools.simrail.backend.collector.journey.domain;

import java.util.regex.Pattern;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Parser for the display name of a train run (for example {@code ROJ - S1} or {@code ECE - "Ludmila"}).
 */
final class TrainNameParser {

  private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s");
  private static final Pattern DELIMITER_CHAR_PATTERN = Pattern.compile("[-–]");
  private static final Pattern TRAIN_CATEGORY_PATTERN = Pattern.compile("^[A-Z]{3}$");
  private static final Pattern TRAIN_LINE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9]*\\d[A-Z0-9]*$");

  private TrainNameParser() {
    throw new UnsupportedOperationException();
  }

  /**
   * Parses the given train name, extracting the category, line and label from it.
   *
   * @param trainName the name of the train to parse.
   * @return the information that was parsed from the given train name.
   */
  static @NonNull Result parseTrainName(@NonNull String trainName) {
    // removing all whitespace simplifies the handling of the name parts
    var cleanedName = WHITESPACE_PATTERN.matcher(trainName).replaceAll("");

    var result = Result.EMPTY;
    for (var part : DELIMITER_CHAR_PATTERN.split(cleanedName)) {
      if (part.isEmpty()) {
        continue;
      }

      if (TRAIN_CATEGORY_PATTERN.matcher(part).matches()) {
        // train category
        result = result.withCategory(part);
      } else if (part.startsWith("\"") && part.endsWith("\"")) {
        // train label
        result = result.withLabel(part.replace("\"", ""));
      } else if (TRAIN_LINE_PATTERN.matcher(part).matches()) {
        // train line
        result = result.withLine(part);
      } else if (result.category() == null) {
        // unknown parts are assumed to be the external category, unless a category was already found
        result = result.withCategory(part);
      }
    }

    return result;
  }

  /**
   * The information that was parsed from a train name.
   *
   * @param category the category parsed from the name, null if the name contains no category.
   * @param line     the line parsed from the name, null if the name contains no line.
   * @param label    the label parsed from the name, null if the name contains no label.
   */
  record Result(@Nullable String category, @Nullable String line, @Nullable String label) {

    private static final Result EMPTY = new Result(null, null, null);

    /**
     * Returns a copy of this result with the given category.
     *
     * @param category the category to use.
     * @return a copy of this result with the given category.
     */
    @NonNull Result withCategory(@NonNull String category) {
      return new Result(category, this.line, this.label);
    }

    /**
     * Returns a copy of this result with the given line.
     *
     * @param line the line to use.
     * @return a copy of this result with the given line.
     */
    @NonNull Result withLine(@NonNull String line) {
      return new Result(this.category, line, this.label);
    }

    /**
     * Returns a copy of this result with the given label.
     *
     * @param label the label to use.
     * @return a copy of this result with the given label.
     */
    @NonNull Result withLabel(@NonNull String label) {
      return new Result(this.category, this.line, label);
    }
  }
}
