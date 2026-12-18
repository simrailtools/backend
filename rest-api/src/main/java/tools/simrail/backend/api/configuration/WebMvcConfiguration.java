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

package tools.simrail.backend.api.configuration;

import java.time.Duration;
import org.jspecify.annotations.NonNull;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web configuration of the api: cors for all routes and the static api documentation.
 */
@Configuration(proxyBeanMethods = false)
final class WebMvcConfiguration implements WebMvcConfigurer {

  /**
   * The path of the OpenAPI spec, copied into the docs resources by the build.
   */
  private static final String OPENAPI_SPEC_PATH = "/docs/sit-api.yaml";

  /**
   * Allows all origins to call the api, as the api is public and called from browsers (for example simrail.tools).
   */
  @Override
  public void addCorsMappings(@NonNull CorsRegistry registry) {
    registry
      .addMapping("/**")
      .allowedOrigins("*")
      .allowedMethods("GET", "HEAD", "POST")
      .exposedHeaders(HttpHeaders.ETAG, HttpHeaders.LAST_MODIFIED);
  }

  /**
   * Serves the documentation page and the OpenAPI spec from the docs folder of the classpath.
   */
  @Override
  public void addResourceHandlers(@NonNull ResourceHandlerRegistry registry) {
    registry
      .addResourceHandler("/docs/**")
      .addResourceLocations("classpath:/resources/docs/")
      .setCacheControl(CacheControl.maxAge(Duration.ofHours(1)));
  }

  /**
   * Redirects the documentation entrypoint to the documentation page and the stable spec url to the spec file.
   */
  @Override
  public void addViewControllers(@NonNull ViewControllerRegistry registry) {
    registry.addRedirectViewController("/docs", "/docs/index.html");
    registry.addRedirectViewController("/docs/", "/docs/index.html");
    registry.addRedirectViewController("/docs/openapi", OPENAPI_SPEC_PATH);
  }
}
