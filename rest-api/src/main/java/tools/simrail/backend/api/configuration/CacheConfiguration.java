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

package tools.simrail.backend.api.configuration;

import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.Collection;
import org.jspecify.annotations.NonNull;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration of the local caffeine caches. Every {@link Cache} bean in the application context is registered in the
 * cache manager, new caches are added as a bean here (with their name in {@link CacheNames}).
 */
@EnableCaching
@Configuration(proxyBeanMethods = false)
final class CacheConfiguration {

  /**
   * Creates a caffeine backed cache whose entries expire the given time after they were written.
   *
   * @param name             the name of the cache.
   * @param maximumSize      the maximum number of entries in the cache.
   * @param expireAfterWrite the time after which an entry expires.
   * @param allowNullValues  if {@code null} values (for example empty lookup results) should be cached.
   * @return a new caffeine cache with the given settings.
   */
  @SuppressWarnings("NullableProblems")
  private static @NonNull Cache caffeineCache(
    @NonNull String name,
    long maximumSize,
    @NonNull Duration expireAfterWrite,
    boolean allowNullValues
  ) {
    var caffeine = Caffeine.newBuilder()
      .recordStats()
      .maximumSize(maximumSize)
      .expireAfterWrite(expireAfterWrite)
      .build();
    return new CaffeineCache(name, caffeine, allowNullValues);
  }

  @Bean
  public @NonNull CacheManager cacheManager(@NonNull Collection<Cache> caches) {
    var cacheManager = new SimpleCacheManager();
    cacheManager.setCaches(caches);
    return cacheManager;
  }

  @Bean
  public @NonNull Cache serverCache() {
    return caffeineCache(CacheNames.SERVERS, 1_000, Duration.ofSeconds(30), true);
  }

  @Bean
  public @NonNull Cache pointSearchCache() {
    return caffeineCache(CacheNames.POINT_SEARCH, 1_000, Duration.ofMinutes(5), false);
  }

  // caches of the journey and board routes

  @Bean
  public @NonNull Cache journeyCache() {
    return caffeineCache(CacheNames.JOURNEYS, 10_000, Duration.ofSeconds(5), true);
  }

  @Bean
  public @NonNull Cache vehicleSequenceCache() {
    return caffeineCache(CacheNames.VEHICLE_SEQUENCES, 10_000, Duration.ofMinutes(2), true);
  }

  @Bean
  public @NonNull Cache journeyRouteCache() {
    return caffeineCache(CacheNames.JOURNEY_ROUTES, 5_000, Duration.ofMinutes(1), true);
  }

  @Bean
  public @NonNull Cache routePolylineCache() {
    return caffeineCache(CacheNames.ROUTE_POLYLINES, 2_000, Duration.ofDays(1), false);
  }

  @Bean
  public @NonNull Cache boardCache() {
    return caffeineCache(CacheNames.BOARDS, 2_000, Duration.ofSeconds(30), false);
  }
}
