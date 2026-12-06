package com.bondx.exception;

public class YieldConvergenceException extends BondXException {
    public YieldConvergenceException(String message) {
        super("YIELD_CONVERGENCE_FAILURE", message);
    }
}
