package io.orama.marketdata.data.eodhd;

public class EodhdClientException extends RuntimeException {

    public EodhdClientException(String message) {
        super(message);
    }

    public EodhdClientException(String message, Throwable cause) {
        super(message, cause);
    }

}
