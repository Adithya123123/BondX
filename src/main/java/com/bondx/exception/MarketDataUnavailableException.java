package com.bondx.exception;

public class MarketDataUnavailableException extends BondXException {
    public MarketDataUnavailableException(String message) {
        super("MARKET_DATA_UNAVAILABLE", message);
    }
}
