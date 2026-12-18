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

package tools.simrail.backend.collector.server;

import java.util.Arrays;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Extracts the spoken language and the tags from the display name of a server.
 */
final class ServerNameParser {

  // usual server name format: DE1 (Deutsch) [KEINE EVENTS], see https://regex101.com/r/8kPxyF/3
  private static final Pattern SERVER_NAME_PATTERN = Pattern.compile("^.+ \\((?<lang>.+)\\) ?(\\[(?<tags>.+)])?.*$");
  private static final String INTERNATIONAL_LANGUAGE = "International";

  private ServerNameParser() {
    throw new UnsupportedOperationException();
  }

  /**
   * Parses the spoken language and the tags from the given server name.
   *
   * @param serverCode the code of the server.
   * @param serverName the display name of the server.
   * @return the details parsed from the server name.
   */
  public static @NonNull ServerNameDetails parse(@NonNull String serverCode, @NonNull String serverName) {
    if (serverCode.startsWith("xbx")) {
      // Xbox servers are named differently (for example "Xbox Polski 1") and don't have tags
      var nameParts = serverName.split(" ");
      var language = nameParts.length >= 2 ? nameParts[1] : null;
      return new ServerNameDetails(spokenLanguageOrNull(language), Set.of());
    }

    var matcher = SERVER_NAME_PATTERN.matcher(serverName);
    if (!matcher.matches()) {
      // unusual name format, just assume international and no tags
      return new ServerNameDetails(null, Set.of());
    }

    var language = matcher.group("lang").strip();
    var spokenLanguage = serverCode.startsWith("int") ? null : spokenLanguageOrNull(language);
    var tagPart = matcher.group("tags");
    var tags = tagPart == null
      ? Set.<String>of()
      : Arrays.stream(tagPart.split(",")).map(String::strip).filter(tag -> !tag.isEmpty()).collect(Collectors.toSet());
    return new ServerNameDetails(spokenLanguage, tags);
  }

  /**
   * Returns the given language, or null if the language indicates an international server.
   *
   * @param language the language to check.
   * @return the given language, null if the given language is null or international.
   */
  private static @Nullable String spokenLanguageOrNull(@Nullable String language) {
    return language == null || language.equals(INTERNATIONAL_LANGUAGE) ? null : language;
  }

  /**
   * The details that were parsed from a server name.
   *
   * @param spokenLanguage the language spoken on the server, null for international servers.
   * @param tags           the tags of the server, empty if the server has no tags.
   */
  record ServerNameDetails(@Nullable String spokenLanguage, @NonNull Set<String> tags) {

  }
}
