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

package tools.simrail.backend.api.user;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import java.time.Duration;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.StructuredTaskScope;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.simrail.backend.api.generated.openapi.model.User;
import tools.simrail.backend.api.generated.openapi.model.UserDetails;
import tools.simrail.backend.api.generated.openapi.model.UserPlatform;
import tools.simrail.backend.api.user.loader.UserDetailsLoader;

/**
 * Resolves the details of users from their platform. Results (including users that do not exist) are cached for a day,
 * as the upstream apis are slow and rate limited.
 */
@Service
final class UserService {

  private static final Duration CACHE_TTL = Duration.ofDays(1);
  private static final Duration RESOLVE_TIMEOUT = Duration.ofSeconds(15);

  private final Map<UserPlatform, LoadingCache<String, Optional<UserDetails>>> userCacheByPlatform;

  @Autowired
  UserService(@NonNull Collection<UserDetailsLoader> userDetailsLoaders) {
    this.userCacheByPlatform = new EnumMap<>(UserPlatform.class);
    for (var loader : userDetailsLoaders) {
      var cache = Caffeine.newBuilder()
        .recordStats()
        .maximumSize(5000)
        .expireAfterWrite(CACHE_TTL)
        .build(loader);
      this.userCacheByPlatform.put(loader.platform(), cache);
    }
  }

  /**
   * Resolves the details of the given users in parallel. Users that do not exist, cannot be resolved or take too long
   * to resolve are left out.
   *
   * @param users the users to resolve the details of.
   * @return the details of the given users that could be resolved, in no particular order.
   */
  public @NonNull List<UserDetails> findUserDetails(@NonNull Collection<User> users) {
    var joiner = StructuredTaskScope.Joiner.<Optional<UserDetails>>allUntil(_ -> false);
    try (var scope = StructuredTaskScope.open(joiner, config -> config.withTimeout(RESOLVE_TIMEOUT))) {
      for (var user : users) {
        var userCache = this.userCacheByPlatform.get(user.platform());
        scope.fork(() -> userCache.get(user.id()));
      }

      return scope.join().stream()
        .filter(subtask -> subtask.state() == StructuredTaskScope.Subtask.State.SUCCESS)
        .map(StructuredTaskScope.Subtask::get)
        .flatMap(Optional::stream)
        .toList();
    } catch (InterruptedException _) {
      Thread.currentThread().interrupt();
      return List.of();
    }
  }
}
