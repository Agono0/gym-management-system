/*
 * Copyright 2021 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.m3fx.core.color.quantize;

import java.util.Map;
import java.util.Set;

public final class QuantizerCelebi {
  private QuantizerCelebi() {}

  public static Map<Integer, Integer> quantize(int[] pixels, int maxColors) {
    QuantizerWu wu = new QuantizerWu();
    QuantizerResult wuResult = wu.quantize(pixels, maxColors);

    Set<Integer> wuClustersAsObjects = wuResult.colorToCount.keySet();
    int index = 0;
    int[] wuClusters = new int[wuClustersAsObjects.size()];
    for (Integer argb : wuClustersAsObjects) {
      wuClusters[index++] = argb;
    }

    return QuantizerWsmeans.quantize(pixels, wuClusters, maxColors);
  }
}
