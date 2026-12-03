package com.ishika.voiceguard.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.MissingServletRequestParameterException;

/**
 * Turns every error into JSON {@code {"error": "...", "status": n}}. Messages are short and
 * never include a stack trace or internal exception details.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler(BadRequestException.class)
	public ResponseEntity<ApiError> badRequest(BadRequestException ex) {
		return error(HttpStatus.BAD_REQUEST, ex.getMessage());
	}

	@ExceptionHandler({ HttpMessageNotReadableException.class, MissingServletRequestPartException.class,
			MissingServletRequestParameterException.class })
	public ResponseEntity<ApiError> unreadable(Exception ex) {
		return error(HttpStatus.BAD_REQUEST, "request body or file is missing or unreadable");
	}

	@ExceptionHandler(PayloadTooLargeException.class)
	public ResponseEntity<ApiError> tooManyLines(PayloadTooLargeException ex) {
		return error(HttpStatus.CONTENT_TOO_LARGE, ex.getMessage());
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ApiError> uploadTooLarge(MaxUploadSizeExceededException ex) {
		return error(HttpStatus.CONTENT_TOO_LARGE, "uploaded file is too large");
	}

	@ExceptionHandler(MultipartException.class)
	public ResponseEntity<ApiError> badMultipart(MultipartException ex) {
		return error(HttpStatus.BAD_REQUEST, "multipart request could not be read");
	}

	/**
	 * Framework errors that carry their own status (404, 405, 415, ...) keep it; anything
	 * else is an unexpected failure and becomes 500.
	 */
	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiError> other(Exception ex) {
		if (ex instanceof ErrorResponse response && !response.getStatusCode().is5xxServerError()) {
			HttpStatusCode status = response.getStatusCode();
			HttpStatus known = HttpStatus.resolve(status.value());
			return error(status, (known != null) ? known.getReasonPhrase() : "request failed");
		}
		log.error("Unexpected error while handling request", ex);
		return error(HttpStatus.INTERNAL_SERVER_ERROR, "internal server error");
	}

	private static ResponseEntity<ApiError> error(HttpStatusCode status, String message) {
		return ResponseEntity.status(status).body(new ApiError(message, status.value()));
	}

}
