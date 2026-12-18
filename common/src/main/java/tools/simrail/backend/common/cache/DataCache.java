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

import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.MessageLite;
import com.google.protobuf.Parser;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.ToLongFunction;
import java.util.stream.Stream;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;

/**
 * A cache for protobuf messages, backed by Valkey. Values in this cache are versioned, only newer versions replace the
 * current value and are flushed to the backing storage. Reads are always served from the local cache and never hit the
 * backing storage, which is only used to restore the local state (see {@link #pullCacheFromStorage()}).
 *
 * @param <T> the type of the elements being cached.
 */
public final class DataCache<T extends MessageLite> {

  private static final Logger LOGGER = LoggerFactory.getLogger(DataCache.class);

  private static final char KEY_TYPE_PRIMARY = 'P';
  private static final char KEY_TYPE_SECONDARY = 'S';

  // exposed for the cache cleanup
  final long ttlNanos;
  final Map<String, DataCacheNode<T>> localCache;

  private final String name;
  private final Duration ttl;
  private final DataCacheStorage storage;
  private final Parser<T> messageParser;

  // prefixes of all primary and secondary keys of this cache
  private final String primaryKeyPrefix;
  private final String secondaryKeyPrefix;

  // functions to extract data from the cached values
  private final ToLongFunction<T> versionExtractor;
  private final Function<T, String> primaryKeyExtractor;
  private final @Nullable Function<T, String> secondaryKeyExtractor;

  /**
   * Constructs a new data cache whose values are only accessible by their primary key.
   *
   * @param name                the name of the cache, used as the key prefix in the storage.
   * @param ttl                 the time after which values that were not updated are removed from the cache.
   * @param connectionFactory   the factory for the connections to the backing storage.
   * @param messageParser       the parser for the cached messages.
   * @param versionExtractor    the function to extract the version of a cached value.
   * @param primaryKeyExtractor the function to extract the primary key of a cached value.
   */
  public DataCache(
    @NonNull String name,
    @NonNull Duration ttl,
    @NonNull ReactiveRedisConnectionFactory connectionFactory,
    @NonNull Parser<T> messageParser,
    @NonNull ToLongFunction<T> versionExtractor,
    @NonNull Function<T, String> primaryKeyExtractor
  ) {
    this(name, ttl, connectionFactory, messageParser, versionExtractor, primaryKeyExtractor, null);
  }

  /**
   * Constructs a new data cache whose values are accessible by their primary and (optionally) secondary key.
   *
   * @param name                  the name of the cache, used as the key prefix in the storage.
   * @param ttl                   the time after which values that were not updated are removed from the cache.
   * @param connectionFactory     the factory for the connections to the backing storage.
   * @param messageParser         the parser for the cached messages.
   * @param versionExtractor      the function to extract the version of a cached value.
   * @param primaryKeyExtractor   the function to extract the primary key of a cached value.
   * @param secondaryKeyExtractor the function to extract the secondary key of a cached value, null if not needed.
   */
  public DataCache(
    @NonNull String name,
    @NonNull Duration ttl,
    @NonNull ReactiveRedisConnectionFactory connectionFactory,
    @NonNull Parser<T> messageParser,
    @NonNull ToLongFunction<T> versionExtractor,
    @NonNull Function<T, String> primaryKeyExtractor,
    @Nullable Function<T, String> secondaryKeyExtractor
  ) {
    this.name = name;
    this.ttl = ttl;
    this.storage = new DataCacheStorage(connectionFactory);
    this.messageParser = messageParser;
    this.versionExtractor = versionExtractor;
    this.primaryKeyExtractor = primaryKeyExtractor;
    this.secondaryKeyExtractor = secondaryKeyExtractor;

    this.ttlNanos = ttl.toNanos();
    this.localCache = new ConcurrentHashMap<>();

    this.primaryKeyPrefix = this.generateFullKey("", KEY_TYPE_PRIMARY);
    this.secondaryKeyPrefix = this.generateFullKey("", KEY_TYPE_SECONDARY);

    DataCacheCleanupHandler.HANDLER.registerCache(this);
  }

  /**
   * Finds a value that is stored in this cache by the given primary key.
   *
   * @param key the primary key of the value to get.
   * @return the value associated with the given primary key, {@code null} if no value is associated with the key.
   */
  public @Nullable T findByPrimaryKey(@NonNull String key) {
    return this.findByKey(key, KEY_TYPE_PRIMARY);
  }

  /**
   * Finds a value that is stored in this cache by the given secondary key.
   *
   * @param key the secondary key of the value to get.
   * @return the value associated with the given secondary key, {@code null} if no value is associated with the key.
   */
  public @Nullable T findBySecondaryKey(@NonNull String key) {
    return this.findByKey(key, KEY_TYPE_SECONDARY);
  }

  /**
   * Finds a value that is stored in this cache by the given key and key type.
   *
   * @param key     the key of the value to get.
   * @param keyType the type of the key to use for retrieving the value.
   * @return the value associated with the given key, {@code null} if no value is associated with the key.
   */
  private @Nullable T findByKey(@NonNull String key, char keyType) {
    var cacheKey = this.generateFullKey(key, keyType);
    var localNode = this.localCache.get(cacheKey);
    return localNode != null && !localNode.removed ? localNode.value : null;
  }

  /**
   * Creates a snapshot of the values currently in the cache. The returned collection is not updated when a value is
   * added to or removed from the cache.
   *
   * @return a snapshot of the values that are currently in this cache.
   */
  public @NonNull Collection<T> cachedValuesSnapshot() {
    // a node can be marked as removed while the snapshot is taken. this small race is accepted, callers re-compute
    // the snapshot on each call anyway
    return this.localCache.entrySet()
      .stream()
      .filter(entry -> entry.getKey().startsWith(this.primaryKeyPrefix))
      .map(Map.Entry::getValue)
      .filter(cacheNode -> !cacheNode.removed)
      .map(cacheNode -> cacheNode.value)
      .toList();
  }

  /**
   * Updates the value that is stored in the local cache, without flushing it to the backing storage (use
   * {@link #setCachedValue(MessageLite)} for that). The value is only updated if it is newer than the current value.
   *
   * @param value the value to write into the local cache.
   * @return the previous value that was replaced, the given value if there was no previous value, {@code null} if the
   * cache was not changed.
   */
  public @Nullable T updateLocalValue(@NonNull T value) {
    var primaryKey = this.primaryKeyExtractor.apply(value);
    var primaryCacheKey = this.generateFullKey(primaryKey, KEY_TYPE_PRIMARY);
    return this.updateLocalValue(primaryCacheKey, value);
  }

  /**
   * Updates the value that is stored in the local cache using the already computed primary cache key.
   *
   * @param primaryCacheKey the full primary cache key of the value.
   * @param value           the value to write into the local cache.
   * @return the previous value that was replaced, the given value if there was no previous value, {@code null} if the
   * cache was not changed.
   */
  private @Nullable T updateLocalValue(@NonNull String primaryCacheKey, @NonNull T value) {
    var localNode = this.localCache.get(primaryCacheKey);
    if (localNode != null) {
      return localNode.swapToNewVersion(value);
    }

    var newNode = new DataCacheNode<>(this.versionExtractor, value);
    var concurrentNode = this.localCache.putIfAbsent(primaryCacheKey, newNode);
    if (concurrentNode != null) {
      // another thread created the node concurrently, retry with that node
      return this.updateLocalValue(primaryCacheKey, value);
    }

    // the secondary key is only used for reads, so there is no concurrent write to it
    if (this.secondaryKeyExtractor != null) {
      var secondaryKey = this.secondaryKeyExtractor.apply(value);
      var secondaryCacheKey = this.generateFullKey(secondaryKey, KEY_TYPE_SECONDARY);
      this.localCache.put(secondaryCacheKey, newNode);
      if (newNode.removed) {
        // the node was removed concurrently while registering the secondary key
        this.localCache.remove(secondaryCacheKey, newNode);
      }
    }

    // null indicates that nothing changed, so the given value is returned to indicate the initial write
    return value;
  }

  /**
   * Updates or sets the cached value, also flushing the change to the backing storage if the value changed.
   *
   * @param value the new value to write into the cache.
   * @return true if the value changed and was updated, false otherwise.
   */
  public boolean setCachedValue(@NonNull T value) {
    var primaryKey = this.primaryKeyExtractor.apply(value);
    var primaryCacheKey = this.generateFullKey(primaryKey, KEY_TYPE_PRIMARY);
    var previousValue = this.updateLocalValue(primaryCacheKey, value);
    if (previousValue == null) {
      return false;
    }

    this.storage.store(primaryCacheKey, value.toByteArray(), this.ttl);
    return true;
  }

  /**
   * Removes the value associated with the given primary key from this cache and the backing storage, if not already
   * done.
   *
   * @param key the primary key of the value to remove.
   * @return true if the value was removed from the cache, false otherwise.
   */
  public boolean removeByPrimaryKey(@NonNull String key) {
    var removed = this.removeLocallyByPrimaryKey(key);
    if (removed) {
      var primaryCacheKey = this.generateFullKey(key, KEY_TYPE_PRIMARY);
      this.storage.delete(primaryCacheKey);
    }

    return removed;
  }

  /**
   * Removes the value associated with the given primary key from the local cache, if not already done. The backing
   * storage is not updated, use {@link #removeByPrimaryKey(String)} for that.
   *
   * @param key the primary key of the value to remove.
   * @return true if the value was removed from the cache, false otherwise.
   */
  public boolean removeLocallyByPrimaryKey(@NonNull String key) {
    var cacheKey = this.generateFullKey(key, KEY_TYPE_PRIMARY);
    var cacheNode = this.localCache.get(cacheKey);
    return cacheNode != null && cacheNode.markRemoved();
  }

  /**
   * Returns a stream of all cached values whose secondary key is not in the given set of keys.
   *
   * @param keys the secondary keys of the values that should not be returned.
   * @return a stream of all cached values whose secondary key is not in the given set of keys.
   */
  public @NonNull Stream<T> findBySecondaryKeyNotIn(@NonNull Set<String> keys) {
    return this.localCache.entrySet().stream()
      .filter(entry -> entry.getKey().startsWith(this.secondaryKeyPrefix))
      .filter(entry -> {
        var secondaryKey = entry.getKey().substring(this.secondaryKeyPrefix.length());
        return !keys.contains(secondaryKey);
      })
      .map(Map.Entry::getValue)
      .filter(node -> !node.removed)
      .map(node -> node.value);
  }

  /**
   * Replaces the local cache content with the values from the backing storage. Blocks until all values were loaded.
   */
  public void pullCacheFromStorage() {
    // only the values from the storage and updates that happen while pulling should be in the cache afterwards
    this.localCache.clear();

    var keyPattern = this.generateFullKey("*", KEY_TYPE_PRIMARY);
    this.storage.loadAll(keyPattern, storedValue -> {
      try {
        var value = this.messageParser.parseFrom(storedValue);
        this.updateLocalValue(value);
      } catch (InvalidProtocolBufferException exception) {
        LOGGER.warn("Failed to parse stored value of cache {}: {}", this.name, exception.getMessage());
      }
    });
  }

  /**
   * Get the name of this cache.
   *
   * @return the name of this cache.
   */
  public @NonNull String getName() {
    return this.name;
  }

  /**
   * Get the parser for the messages stored in this cache.
   *
   * @return the parser for the messages stored in this cache.
   */
  public @NonNull Parser<T> getMessageParser() {
    return this.messageParser;
  }

  /**
   * Get the count of the locally cached values. This also includes values that are marked as removed.
   *
   * @return the count of the locally cached values.
   */
  public int getLocalCacheSize() {
    var cacheSize = this.localCache.size();
    return this.secondaryKeyExtractor == null ? cacheSize : cacheSize / 2;
  }

  /**
   * Generates the full cache key for the given key and key type.
   *
   * @param key     the key to generate the full key for.
   * @param keyType the type of the key.
   * @return the full cache key for the given key and key type.
   */
  private @NonNull String generateFullKey(@NonNull String key, char keyType) {
    return this.name + ':' + keyType + ':' + key;
  }
}
