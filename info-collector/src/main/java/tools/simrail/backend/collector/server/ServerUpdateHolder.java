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

package tools.simrail.backend.collector.server;

import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import tools.simrail.backend.common.server.SimRailServerScenery;
import tools.simrail.backend.common.update.UpdatableField;
import tools.simrail.backend.common.update.UpdatableFieldGroup;

/**
 * Holder for the live state of a single server, used to detect which fields changed between two collections.
 */
final class ServerUpdateHolder {

  final UUID id;
  final String foreignId;

  // the updatable fields
  final UpdatableFieldGroup fieldGroup;
  final UpdatableField<Boolean> online;
  final UpdatableField<Long> utcOffsetSeconds;
  final UpdatableField<String> spokenLanguage;
  final UpdatableField<Set<String>> tags;
  final UpdatableField<SimRailServerScenery> scenery;

  ServerUpdateHolder(@NonNull UUID id, @NonNull String foreignId) {
    this.id = id;
    this.foreignId = foreignId;

    this.fieldGroup = new UpdatableFieldGroup();
    this.online = this.fieldGroup.createField();
    this.scenery = this.fieldGroup.createField();
    this.tags = this.fieldGroup.createField();
    this.spokenLanguage = this.fieldGroup.createNullableField();

    // it's important to initialize this field (to utc), as the api to get the offset might fail
    this.utcOffsetSeconds = this.fieldGroup.createField();
    this.utcOffsetSeconds.forceUpdateValue(0L);
  }
}
