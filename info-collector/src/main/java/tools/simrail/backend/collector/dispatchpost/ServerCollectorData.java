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

package tools.simrail.backend.collector.dispatchpost;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/**
 * The dispatch post collection state of a single server.
 */
final class ServerCollectorData {

  // mapping of the foreign dispatch post id to the update holder of the post
  final Map<String, DispatchPostUpdateHolder> updateHoldersByForeignId = new ConcurrentHashMap<>();

  private volatile @Nullable String dispatchPostEtag;

  /**
   * Get the etag of the last dispatch post response that was fully processed.
   *
   * @return the etag of the last processed dispatch post response, null if no response was processed yet.
   */
  public @Nullable String dispatchPostEtag() {
    return this.dispatchPostEtag;
  }

  /**
   * Sets the etag of the last dispatch post response that was fully processed.
   *
   * @param dispatchPostEtag the etag of the processed dispatch post response, null if the response had no etag.
   */
  public void updateDispatchPostEtag(@Nullable String dispatchPostEtag) {
    this.dispatchPostEtag = dispatchPostEtag;
  }
}
