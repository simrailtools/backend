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

package tools.simrail.backend.external.steam;

import java.io.IOException;
import java.net.URI;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.support.HttpRequestWrapper;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Request interceptor that appends the steam web api key as the {@code key} query parameter to each request.
 *
 * @param apiKey the steam web api key to append to the requests.
 */
public record SteamApiKeyInterceptor(@NonNull String apiKey) implements ClientHttpRequestInterceptor {

  /**
   * {@inheritDoc}
   */
  @Override
  public @NonNull ClientHttpResponse intercept(
    @NonNull HttpRequest request,
    byte @NonNull [] body,
    @NonNull ClientHttpRequestExecution execution
  ) throws IOException {
    // the uri of the request is already encoded, steam api keys only consist of hex chars and need no encoding
    var uriWithKey = UriComponentsBuilder.fromUri(request.getURI())
      .replaceQueryParam("key", this.apiKey)
      .build(true)
      .toUri();
    return execution.execute(new KeyedRequest(request, uriWithKey), body);
  }

  /**
   * A request that delegates to the original request, but uses the uri that contains the api key.
   */
  private static final class KeyedRequest extends HttpRequestWrapper {

    private final URI uri;

    private KeyedRequest(@NonNull HttpRequest request, @NonNull URI uri) {
      super(request);
      this.uri = uri;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public @NonNull URI getURI() {
      return this.uri;
    }
  }
}
