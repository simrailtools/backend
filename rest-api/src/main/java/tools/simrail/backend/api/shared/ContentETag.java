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

package tools.simrail.backend.api.shared;

import org.jspecify.annotations.NonNull;
import org.springframework.util.DigestUtils;
import tools.jackson.databind.json.JsonMapper;

/**
 * Computes entity tags of static data (points, railcars) that only changes with a new release of the api.
 */
public final class ContentETag {

  private ContentETag() {
    throw new UnsupportedOperationException();
  }

  /**
   * Computes a strong entity tag from the json representation of the given value. The json representation is used
   * (instead of for example the hash code) because it is the same on all api instances.
   *
   * @param jsonMapper the JSON mapper to serialize the given value with.
   * @param value      the value to compute the entity tag of.
   * @return the quoted entity tag of the given value.
   */
  public static @NonNull String of(@NonNull JsonMapper jsonMapper, @NonNull Object value) {
    var json = jsonMapper.writeValueAsBytes(value);
    return '"' + DigestUtils.md5DigestAsHex(json) + '"';
  }
}
