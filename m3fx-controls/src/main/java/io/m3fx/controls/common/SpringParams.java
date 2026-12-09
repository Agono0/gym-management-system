package io.m3fx.controls.common;

import io.m3fx.core.token.MotionTokens.SpringToken;

public record SpringParams(double stiffness, double dampingRatio) {
    public static SpringParams fromToken(SpringToken token) {
        return new SpringParams(token.stiffness(), token.dampingRatio());
    }
}
