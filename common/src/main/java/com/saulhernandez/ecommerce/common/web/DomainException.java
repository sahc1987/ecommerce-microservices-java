package com.saulhernandez.ecommerce.common.web;

import org.springframework.http.HttpStatus;

/** Business error with a stable code; rendered as ProblemDetail by {@link ApiExceptionHandler}. */
public class DomainException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  private final HttpStatus status;
  private final String code;

  public DomainException(HttpStatus status, String code, String message) {
    super(message);
    this.status = status;
    this.code = code;
  }

  public HttpStatus status() {
    return status;
  }

  public String code() {
    return code;
  }
}
