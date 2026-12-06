package com.bondx.exception;

public class ResourceNotFoundException extends BondXException {
    public ResourceNotFoundException(String message) {
        super("RESOURCE_NOT_FOUND", message);
    }
}
