package br.com.tr.personal_finance_api.interfaces.exception;

public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}