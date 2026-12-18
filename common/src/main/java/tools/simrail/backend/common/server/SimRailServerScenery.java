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

package tools.simrail.backend.common.server;

/**
 * The possible sceneries that can be available on a server.
 */
public enum SimRailServerScenery {

  /**
   * Full map including all map parts.
   */
  FULL,
  /**
   * Map between Warsaw-Lodz and Warsaw-Psary.
   */
  WARSAW_LODZ_PSARY,
  /**
   * Map between Warsaw-Lodz and Warsaw-Krakow.
   */
  WARSAW_LODZ_KRAKOW,
  /**
   * Map between Warsaw-Lodz and Warsaw-Katowice.
   */
  WARSAW_LODZ_KATOWICE,
  /**
   * Full map without the Lublin region (Warsaw-Lodz, Warsaw-Krakow and Warsaw-Katowice).
   */
  WARSAW_LODZ_KRAKOW_KATOWICE,
  /**
   * Map between Warsaw-Katowice and Warsaw-Krakow.
   */
  WARSAW_KATOWICE_KRAKOW,
  /**
   * Map between Katowice-Psary and Katowice-Kozlow.
   */
  KATOWICE_PSARY_KOZLOW,
  /**
   * Map between Deblin-Lublin and Lublin-Chelm.
   */
  DEBLIN_LUBLIN_CHELM,
}
