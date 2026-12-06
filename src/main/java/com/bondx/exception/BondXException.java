package com.bondx.exception;

/**
 * Base exception for all domain and calculation errors in BondX.
 */
public abstract class BondXException extends RuntimeException {

    private final String errorCode;

    protected BondXException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    protected BondXException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
