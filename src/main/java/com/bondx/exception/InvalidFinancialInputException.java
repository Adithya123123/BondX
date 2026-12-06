package com.bondx.exception;

public class InvalidFinancialInputException extends BondXException {
    public InvalidFinancialInputException(String message) {
        super("INVALID_FINANCIAL_INPUT", message);
    }
}
