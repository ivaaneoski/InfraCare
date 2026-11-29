package com.infracare.contracts;

public class ActionCatalogueException extends RuntimeException {
    public ActionCatalogueException(String message) {
        super(message);
    }

    public ActionCatalogueException(String message, Throwable cause) {
        super(message, cause);
    }
}
