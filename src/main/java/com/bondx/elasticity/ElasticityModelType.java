package com.bondx.elasticity;

public enum ElasticityModelType {
    /** Isoelastic curve: Q(P) = Q0 * (P / P0)^epsilon */
    CONSTANT_ELASTICITY,
    /** Local linear approximation: Q(P) = max(0, Q0 * (1 + epsilon * (P - P0) / P0)) */
    LINEAR
}
