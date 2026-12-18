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
 * Thrown when a request is syntactically valid, but its parameters cannot be processed (for example a time window that
 * is too long). Plain validation errors of single parameters are handled by bean validation instead.
 */
public final class InvalidRequestException extends ApiErrorException {

  /**
   * Constructs a new invalid request error.
   *
   * @param errorCode the error code that identifies the problem with the request.
   * @param detail    a human-readable explanation of the problem.
   */
  public InvalidRequestException(@NonNull ErrorCode errorCode, @NonNull String detail) {
    super(HttpStatus.BAD_REQUEST, errorCode, detail);
  }
}
