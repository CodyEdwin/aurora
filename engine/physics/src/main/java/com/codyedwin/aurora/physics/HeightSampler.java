package com.codyedwin.aurora.physics;

/** Analytic ground height source (terrain). */
@FunctionalInterface
public interface HeightSampler {
    float height(float x, float z);
}
