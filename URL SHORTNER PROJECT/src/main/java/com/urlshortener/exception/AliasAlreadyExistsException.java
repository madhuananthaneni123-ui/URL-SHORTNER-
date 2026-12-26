package com.urlshortener.exception;

public class AliasAlreadyExistsException extends RuntimeException {
    public AliasAlreadyExistsException(String alias) {
        super("The custom alias '" + alias + "' is already taken or reserved. Please choose another one.");
    }
}
