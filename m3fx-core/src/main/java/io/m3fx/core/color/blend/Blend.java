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


package io.m3fx.core.color.blend;

import io.m3fx.core.color.hct.Cam16;
import io.m3fx.core.color.hct.Hct;
import io.m3fx.core.color.utils.ColorUtils;
import io.m3fx.core.color.utils.MathUtils;

public class Blend {
  private Blend() {}

  public static int harmonize(int designColor, int sourceColor) {
    Hct fromHct = Hct.fromInt(designColor);
    Hct toHct = Hct.fromInt(sourceColor);
    double differenceDegrees = MathUtils.differenceDegrees(fromHct.getHue(), toHct.getHue());
    double rotationDegrees = Math.min(differenceDegrees * 0.5, 15.0);
    double outputHue =
        MathUtils.sanitizeDegreesDouble(
            fromHct.getHue()
                + rotationDegrees * MathUtils.rotationDirection(fromHct.getHue(), toHct.getHue()));
    return Hct.from(outputHue, fromHct.getChroma(), fromHct.getTone()).toInt();
  }

  public static int hctHue(int from, int to, double amount) {
    int ucs = cam16Ucs(from, to, amount);
    Cam16 ucsCam = Cam16.fromInt(ucs);
    Cam16 fromCam = Cam16.fromInt(from);
    Hct blended = Hct.from(ucsCam.getHue(), fromCam.getChroma(), ColorUtils.lstarFromArgb(from));
    return blended.toInt();
  }

  public static int cam16Ucs(int from, int to, double amount) {
    Cam16 fromCam = Cam16.fromInt(from);
    Cam16 toCam = Cam16.fromInt(to);
    double jstar = MathUtils.lerp(fromCam.getJstar(), toCam.getJstar(), amount);
    double astar = MathUtils.lerp(fromCam.getAstar(), toCam.getAstar(), amount);
    double bstar = MathUtils.lerp(fromCam.getBstar(), toCam.getBstar(), amount);
    return Cam16.fromUcs(jstar, astar, bstar).toInt();
  }
}

