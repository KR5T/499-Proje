package edu.baskent.lanlink.common;

/** Bozuk veya kurala aykırı bir protokol satırı; hangi ERR kodunun döneceğini taşır. */
public class ProtocolException extends Exception {
    public final ErrorCode error;

    public ProtocolException(ErrorCode error) {
        super(error.name());
        this.error = error;
    }
}
