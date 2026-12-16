package com.medirandevu.common.web;

/** 400 – a list was asked to be sorted by a field that is not offered. */
public class InvalidPageRequestException extends RuntimeException {
    public InvalidPageRequestException(String message) { super(message); }
}
