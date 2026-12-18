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

package tools.simrail.backend.api.user.loader;

import com.github.benmanes.caffeine.cache.CacheLoader;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import tools.simrail.backend.api.generated.openapi.model.UserDetails;
import tools.simrail.backend.api.generated.openapi.model.UserPlatform;

/**
 * Loads the details of users of a single platform from an upstream api. The loader returns an empty optional if the
 * user does not exist and throws an exception if the details could not be loaded.
 */
public interface UserDetailsLoader extends CacheLoader<String, Optional<UserDetails>> {

  /**
   * Get the platform of the users that this loader loads.
   *
   * @return the platform of the users that this loader loads.
   */
  @NonNull UserPlatform platform();
}
