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

package tools.simrail.backend.common.cache;

import java.time.Duration;
import java.util.function.Consumer;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.RedisSerializer;
import reactor.core.publisher.Mono;

/**
 * The backing storage (Valkey) of a data cache. Values are stored as raw bytes with a string key. Writes are executed
 * asynchronously in a fire-and-forget manner: the local cache is the source of truth, the storage only exists to
 * restore the cache state after a restart.
 */
final class DataCacheStorage {

  private static final int SCAN_BATCH_SIZE = 1000;
  private static final Logger LOGGER = LoggerFactory.getLogger(DataCacheStorage.class);

  private final ReactiveRedisTemplate<String, byte[]> redisTemplate;

  /**
   * Constructs a new data cache storage that uses the given connection factory.
   *
   * @param connectionFactory the connection factory to use for the storage connections.
   */
  DataCacheStorage(@NonNull ReactiveRedisConnectionFactory connectionFactory) {
    var serializationContext = RedisSerializationContext
      .<String, byte[]>newSerializationContext(RedisSerializer.string())
      .value(RedisSerializer.byteArray())
      .build();
    this.redisTemplate = new ReactiveRedisTemplate<>(connectionFactory, serializationContext);
  }

  /**
   * Fires the given storage operation without waiting for its completion. Failures are only logged.
   *
   * @param operation   the operation to fire.
   * @param description a description of the operation, used in the log message on failure.
   */
  private static void fireAndForget(@NonNull Mono<?> operation, @NonNull String description) {
    operation
      .doOnError(ex -> LOGGER.warn("Data cache storage operation failed ({}): {}", description, ex.getMessage()))
      .onErrorComplete()
      .subscribe();
  }

  /**
   * Stores the given value with the given key in the storage, replacing the previous value.
   *
   * @param key   the key of the value to store.
   * @param value the value to store.
   * @param ttl   the time after which the value expires in the storage.
   */
  void store(@NonNull String key, byte @NonNull [] value, @NonNull Duration ttl) {
    fireAndForget(this.redisTemplate.opsForValue().set(key, value, ttl), "store " + key);
  }

  /**
   * Deletes the value with the given key from the storage.
   *
   * @param key the key of the value to delete.
   */
  void delete(@NonNull String key) {
    fireAndForget(this.redisTemplate.delete(key), "delete " + key);
  }

  /**
   * Loads all values whose key matches the given pattern from the storage and passes them to the given consumer. This
   * method blocks until all values were loaded.
   *
   * @param keyPattern    the glob-style pattern that the keys of the values to load must match.
   * @param valueConsumer the consumer to call for each loaded value.
   */
  void loadAll(@NonNull String keyPattern, @NonNull Consumer<byte[]> valueConsumer) {
    var scanOptions = ScanOptions.scanOptions().match(keyPattern).count(SCAN_BATCH_SIZE).build();
    var valueBatches = this.redisTemplate.scan(scanOptions)
      .buffer(SCAN_BATCH_SIZE)
      .concatMap(keys -> this.redisTemplate.opsForValue().multiGet(keys));
    for (var values : valueBatches.toIterable()) {
      for (var value : values) {
        //noinspection ConstantValue - MGET might return null, this warning is false
        if (value != null) {
          valueConsumer.accept(value);
        }
      }
    }
  }
}
