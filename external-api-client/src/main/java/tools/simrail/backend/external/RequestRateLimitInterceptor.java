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

package tools.simrail.backend.external;

import io.github.resilience4j.ratelimiter.RateLimiter;
import java.io.IOException;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Request interceptor that acquires a permission from the given rate limiter before each request.
 *
 * @param rateLimiter the rate limiter to acquire the request permissions from.
 */
record RequestRateLimitInterceptor(@NonNull RateLimiter rateLimiter) implements ClientHttpRequestInterceptor {

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ClientHttpResponse intercept(
    @NonNull HttpRequest request,
    byte @NonNull [] body,
    @NonNull ClientHttpRequestExecution execution
  ) throws IOException {
    if (!this.rateLimiter.acquirePermission()) {
      throw new IOException("Too many requests were pending for too long! group: " + this.rateLimiter.getName());
    }

    return execution.execute(request, body);
  }
}
