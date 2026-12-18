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

package tools.simrail.backend.api.journey.domain;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The state of a journey as a whole, which influences the realtime state of its events.
 *
 * @param cancelled     if the whole journey was canceled (never started driving).
 * @param firstSeenTime the time when the journey was first seen driving, null if it did not start yet.
 * @param lastSeenTime  the time when the journey was last seen driving, null if it is still driving or did not start.
 */
public record JourneyStatus(boolean cancelled, @Nullable Instant firstSeenTime, @Nullable Instant lastSeenTime) {

  /**
   * Get if the journey was removed from the server, meaning that it will not confirm any more events.
   *
   * @return true if the journey was removed from the server, false otherwise.
   */
  public boolean removed() {
    return this.lastSeenTime != null;
  }
}
