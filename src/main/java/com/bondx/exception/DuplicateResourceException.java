package com.bondx.exception;

public class DuplicateResourceException extends BondXException {
    public DuplicateResourceException(String message) {
        super("DUPLICATE_RESOURCE", message);
    }
}
