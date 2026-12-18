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

package tools.simrail.backend.api.error;

import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpStatus;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;

/**
 * Thrown when a requested resource does not exist.
 */
public final class ResourceNotFoundException extends ApiErrorException {

  /**
   * Constructs a new not found error for the resource with the given id.
   *
   * @param errorCode    the error code that identifies the type of resource, for example {@code JOURNEY_NOT_FOUND}.
   * @param resourceName the human-readable name of the type of resource, for example {@code Journey}.
   * @param resourceId   the id of the resource that was requested.
   */
  public ResourceNotFoundException(
    @NonNull ErrorCode errorCode,
    @NonNull String resourceName,
    @NonNull Object resourceId
  ) {
    super(HttpStatus.NOT_FOUND, errorCode, resourceName + " with id '" + resourceId + "' not found");
    this.setExtension("id", resourceId.toString());
  }
}
