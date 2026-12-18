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

package tools.simrail.backend.common.signal;

import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Provides the platform and track of signals, loaded from the bundled {@code data/signals.json} file.
 */
@Service
public final class PlatformSignalProvider {

  // point id -> signal id -> signal, visible for testing only
  final Map<UUID, Map<String, PlatformSignal>> signalsByPointAndId;

  @Autowired
  PlatformSignalProvider(
    @NonNull JsonMapper jsonMapper,
    @NonNull @Value("classpath:data/signals.json") Resource signalsResource
  ) throws IOException {
    var signalListType = jsonMapper.getTypeFactory().constructCollectionType(List.class, PlatformSignal.class);
    try (var inputStream = signalsResource.getInputStream()) {
      List<PlatformSignal> signals = jsonMapper.readValue(inputStream, signalListType);
      this.signalsByPointAndId = signals.stream().collect(Collectors.groupingBy(
        PlatformSignal::pointId,
        Collectors.toMap(PlatformSignal::signalId, Function.identity())));
    }
  }

  /**
   * Finds the information about a single signal by the point where the signal is located and the id of the signal.
   *
   * @param pointId  the id of the point where the signal is located.
   * @param signalId the id of the signal to get the information of.
   * @return an optional holding the signal info of the point and signal id, if one exists.
   */
  public @NonNull Optional<PlatformSignal> findSignalInfo(@NonNull UUID pointId, @NonNull String signalId) {
    return Optional.ofNullable(this.signalsByPointAndId.get(pointId)).map(signalsById -> signalsById.get(signalId));
  }

  /**
   * Get all platform signals that are located at the given point.
   *
   * @param pointId the id of the point to get the signals of.
   * @return the signals that are located at the point, an empty collection if there are none.
   */
  public @NonNull Collection<PlatformSignal> findSignalsByPoint(@NonNull UUID pointId) {
    var signalsById = this.signalsByPointAndId.get(pointId);
    return signalsById == null ? List.of() : signalsById.values();
  }
}
