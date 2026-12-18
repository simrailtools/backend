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

package tools.simrail.backend.database.converter;

import org.jooq.JSONB;
import org.jooq.impl.AbstractConverter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base for jOOQ converters that map jsonb columns to typed java values using jackson.
 *
 * @param <U> the java type of the JSON content.
 */
abstract class AbstractJsonbConverter<U> extends AbstractConverter<JSONB, U> {

  private static final JsonMapper JSON_MAPPER = JsonMapper.shared();

  private final TypeReference<U> typeReference;

  /**
   * Constructs a new jsonb converter for the given type.
   *
   * @param typeReference the full generic type of the json content.
   * @param userType      the raw type of the json content.
   */
  @SuppressWarnings("unchecked")
  AbstractJsonbConverter(@NonNull TypeReference<U> typeReference, @NonNull Class<?> userType) {
    super(JSONB.class, (Class<U>) userType);
    this.typeReference = typeReference;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @Nullable U from(@Nullable JSONB databaseObject) {
    return databaseObject == null ? null : JSON_MAPPER.readValue(databaseObject.data(), this.typeReference);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @Nullable JSONB to(@Nullable U userObject) {
    return userObject == null ? null : JSONB.jsonb(JSON_MAPPER.writeValueAsString(userObject));
  }
}
