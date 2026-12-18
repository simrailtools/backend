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

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jspecify.annotations.NonNull;

/**
 * A text normalized for searching: lower case, without diacritics and with every run of punctuation and whitespace
 * replaced by a single space. Also holds the trigrams of the text and of each of its words for similarity matching.
 */
final class SearchText {

  private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
  private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^\\p{L}\\p{N}]+");

  private final String text;
  private final Set<String> trigrams;
  private final List<Set<String>> wordTrigrams;

  /**
   * Constructs a new search text from the given already normalized text.
   *
   * @param text the normalized text.
   */
  private SearchText(@NonNull String text) {
    this.text = text;
    this.trigrams = computeTrigrams(text);
    this.wordTrigrams = Arrays.stream(text.split(" ")).map(SearchText::computeTrigrams).toList();
  }

  /**
   * Creates a new search text by normalizing the given input.
   *
   * @param input the input to create the search text from.
   * @return a new search text for the given input.
   */
  static @NonNull SearchText of(@NonNull String input) {
    return new SearchText(normalize(input));
  }

  /**
   * Normalizes the given input: converts it to lower case, strips all diacritics and replaces every run of characters
   * that are neither letters nor digits with a single space.
   *
   * @param input the input to normalize.
   * @return the normalized input.
   */
  static @NonNull String normalize(@NonNull String input) {
    // NFD does not decompose 'ł' as it is a letter of its own in polish, so it is mapped explicitly
    var lowerCase = input.toLowerCase(Locale.ROOT).replace('ł', 'l');
    var decomposed = Normalizer.normalize(lowerCase, Normalizer.Form.NFD);
    var withoutDiacritics = COMBINING_MARKS.matcher(decomposed).replaceAll("");
    return NON_ALPHANUMERIC.matcher(withoutDiacritics).replaceAll(" ").strip();
  }

  /**
   * Computes the trigrams of the given text. The text is padded with a space on both sides, so that the start and end
   * of the text are weighted and texts with less than three characters still have trigrams.
   *
   * @param text the text to compute the trigrams of.
   * @return the trigrams of the given text.
   */
  private static @NonNull Set<String> computeTrigrams(@NonNull String text) {
    var paddedText = ' ' + text + ' ';
    return IntStream.rangeClosed(0, paddedText.length() - 3)
      .mapToObj(index -> paddedText.substring(index, index + 3))
      .collect(Collectors.toUnmodifiableSet());
  }

  /**
   * Computes the dice coefficient of the given trigram sets: twice the shared trigrams divided by the total trigrams.
   *
   * @param first  the first trigram set.
   * @param second the second trigram set.
   * @return the dice coefficient of the given trigram sets, between 0 (nothing shared) and 1 (identical).
   */
  private static double diceCoefficient(@NonNull Set<String> first, @NonNull Set<String> second) {
    var sharedTrigrams = first.stream().filter(second::contains).count();
    return 2.0 * sharedTrigrams / (first.size() + second.size());
  }

  /**
   * Get the normalized text.
   *
   * @return the normalized text.
   */
  @NonNull String text() {
    return this.text;
  }

  /**
   * Get if the normalized text is empty, for example because the input only consisted of punctuation.
   *
   * @return true if the normalized text is empty, false otherwise.
   */
  boolean isEmpty() {
    return this.text.isEmpty();
  }

  /**
   * Computes the trigram similarity of the given query to this text. The query is compared to the full text and to each
   * word of this text, the best result is returned. This prevents long texts from getting a low similarity only because
   * the query covers just one of the words.
   *
   * @param query the query to compute the similarity of.
   * @return the similarity of the given query to this text, between 0 (nothing in common) and 1 (identical).
   */
  double similarityTo(@NonNull SearchText query) {
    var bestWordSimilarity = this.wordTrigrams.stream()
      .mapToDouble(trigramsOfWord -> diceCoefficient(trigramsOfWord, query.trigrams))
      .max()
      .orElse(0);
    return Math.max(diceCoefficient(this.trigrams, query.trigrams), bestWordSimilarity);
  }
}
