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
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientHttpServiceGroupConfigurer;
import org.springframework.web.service.registry.HttpServiceGroup;
import org.springframework.web.service.registry.HttpServiceGroupConfigurer;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.simrail.backend.external.steam.SteamApiKeyInterceptor;

/**
 * Configures the rest clients of the upstream api http service groups.
 */
final class ExternalApiClientGroupConfigurer implements RestClientHttpServiceGroupConfigurer {

  static final String STEAM_GROUP = "steam";
  static final String SIMKOL_GROUP = "simkol";
  static final String BROUTER_GROUP = "brouter";
  static final String PLAYERDB_GROUP = "playerdb";
  static final String SIMRAIL_AWS_GROUP = "simrail-aws";
  static final String SIMRAIL_PANEL_GROUP = "simrail-panel";
  static final String SIMRAIL_AWS_CONTENT_GROUP = "simrail-aws-content";

  private final String steamApiKey;
  private final JacksonJsonHttpMessageConverter jsonConverter;

  ExternalApiClientGroupConfigurer(@NonNull String steamApiKey) {
    this.steamApiKey = steamApiKey;
    this.jsonConverter = new JacksonJsonHttpMessageConverter(createUpstreamJsonMapper());
  }

  /**
   * Creates the json mapper for the upstream responses. The upstream apis are not under our control: unknown properties
   * are ignored and missing values of primitive fields are decoded as their default value instead of failing.
   *
   * @return the JSON mapper for the upstream responses.
   */
  private static @NonNull JsonMapper createUpstreamJsonMapper() {
    return JsonMapper.builder()
      .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
      .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
      .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
      .build();
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public void configureGroups(HttpServiceGroupConfigurer.@NonNull Groups<RestClient.Builder> groups) {
    groups.forEachClient(this::configureClient);
  }

  /**
   * Runs after the configurers of Spring Boot, so that the json converter of the upstreams replaces the one of the
   * app.
   *
   * @return the lowest precedence.
   */
  @Override
  public int getOrder() {
    return Ordered.LOWEST_PRECEDENCE;
  }

  /**
   * Replaces all json converters in the given list with the json converter for the upstream responses. Spring Boot adds
   * the converter beans of the application as custom converters, which take precedence over the json converter that is
   * set on the converter builder.
   *
   * @param converters the final list of the message converters of a client.
   */
  private void replaceJsonConverters(@NonNull List<HttpMessageConverter<?>> converters) {
    converters.replaceAll(
      converter -> converter instanceof JacksonJsonHttpMessageConverter ? this.jsonConverter : converter);
  }

  /**
   * Applies the settings of the given group to the given client builder.
   *
   * @param group   the http service group to which the client belongs.
   * @param builder the builder of the client to configure.
   */
  private void configureClient(@NonNull HttpServiceGroup group, RestClient.@NonNull Builder builder) {
    builder.configureMessageConverters(converters -> converters
      .withJsonConverter(this.jsonConverter)
      .configureMessageConvertersList(this::replaceJsonConverters));
    if (STEAM_GROUP.equals(group.name())) {
      builder.requestInterceptor(new SteamApiKeyInterceptor(this.steamApiKey));
    }
    if (SIMRAIL_AWS_GROUP.equals(group.name())) {
      // upstreams limits requests to the API to 10/s, so we limit to 5/s to leave a bit of headroom
      var rateLimiterConfig = RateLimiterConfig.custom()
        .limitForPeriod(1)
        .timeoutDuration(Duration.ofSeconds(15))
        .limitRefreshPeriod(Duration.ofMillis(200))
        .build();
      var rateLimiter = RateLimiter.of(SIMRAIL_AWS_GROUP, rateLimiterConfig);
      builder.requestInterceptor(new RequestRateLimitInterceptor(rateLimiter));
    }
    if (PLAYERDB_GROUP.equals(group.name())) {
      builder.defaultStatusHandler(HttpStatusCode::isError, (_, _) -> {
        // the api reports errors as a json body, which is decoded like a successful response
      });
    }
  }
}
