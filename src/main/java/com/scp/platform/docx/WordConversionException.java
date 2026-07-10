package com.scp.platform.docx;

/** Thrown when an uploaded .docx file can't be parsed/converted — treated as a bad request. */
public class WordConversionException extends RuntimeException {

    public WordConversionException(String message, Throwable cause) {
        super(message, cause);
    }
}
