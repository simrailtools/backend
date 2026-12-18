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

package tools.simrail.backend.external;

import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.support.RestClientHttpServiceGroupConfigurer;
import org.springframework.web.service.registry.ImportHttpServices;
import tools.simrail.backend.external.brouter.BRouterApiClient;
import tools.simrail.backend.external.playerdb.PlayerDbApiClient;
import tools.simrail.backend.external.simkol.SimKolApiClient;
import tools.simrail.backend.external.sraws.SimRailAwsApiClient;
import tools.simrail.backend.external.sraws.SimRailIntAwsApiClient;
import tools.simrail.backend.external.srpanel.SimRailPanelApiClient;
import tools.simrail.backend.external.steam.SteamApiClient;

/**
 * Registers the clients of the upstream apis as beans. Each upstream is an http service group, the base url and the
 * timeouts of a group are configured in {@code external-api-clients.yaml} as
 * {@code spring.http.serviceclient.<group>}.
 */
@Configuration(proxyBeanMethods = false)
@ImportHttpServices(group = ExternalApiClientGroupConfigurer.STEAM_GROUP, types = SteamApiClient.class)
@ImportHttpServices(group = ExternalApiClientGroupConfigurer.SIMKOL_GROUP, types = SimKolApiClient.class)
@ImportHttpServices(group = ExternalApiClientGroupConfigurer.BROUTER_GROUP, types = BRouterApiClient.class)
@ImportHttpServices(group = ExternalApiClientGroupConfigurer.PLAYERDB_GROUP, types = PlayerDbApiClient.class)
@ImportHttpServices(group = ExternalApiClientGroupConfigurer.SIMRAIL_AWS_GROUP, types = SimRailAwsApiClient.class)
@ImportHttpServices(group = ExternalApiClientGroupConfigurer.SIMRAIL_PANEL_GROUP, types = SimRailPanelApiClient.class)
@ImportHttpServices(group = ExternalApiClientGroupConfigurer.SIMRAIL_AWS_CONTENT_GROUP, types = SimRailIntAwsApiClient.class)
public final class ExternalApiClientConfiguration {

  /**
   * Applies the settings to the http service groups that cannot be expressed as properties.
   *
   * @param steamApiKey the key for the steam web api, empty if not configured.
   * @return the configurer for the upstream api http service groups.
   */
  @Bean
  public @NonNull RestClientHttpServiceGroupConfigurer externalApiClientGroupConfigurer(
    @Value("${sit.steam.api-key:${STEAM_API_KEY:}}") String steamApiKey
  ) {
    return new ExternalApiClientGroupConfigurer(steamApiKey);
  }
}
