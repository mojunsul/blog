package io.github.mojunsul.blog.global.exception;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import io.github.mojunsul.blog.global.exception.ProblemDetailFactory.FieldError;
import jakarta.servlet.http.HttpServletRequest;

/** 모든 에러를 ProblemDetail(RFC 9457) + 확장 필드 {@code code}, {@code errors}로 변환한다. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	// 바인딩 실패의 기본 메시지는 클래스명이 담긴 프레임워크 내부 메시지라 노출하지 않는다
	private static final String BINDING_FAILURE_REASON = "형식이 올바르지 않습니다";

	@ExceptionHandler(BusinessException.class)
	ProblemDetail handleBusiness(BusinessException e, HttpServletRequest request) {
		log.warn("Business exception: code={}, path={}", e.errorCode().name(), request.getRequestURI());
		return ProblemDetailFactory.of(e.errorCode(), request.getRequestURI(), List.of());
	}

	@ExceptionHandler(Exception.class)
	ProblemDetail handleUnexpected(Exception e, HttpServletRequest request) {
		log.error("Unhandled exception on {}", request.getRequestURI(), e);
		return ProblemDetailFactory.of(ErrorCode.INTERNAL_ERROR, request.getRequestURI(), List.of());
	}

	// 재정의하지 않으면 code 없는 413이 된다
	@Override
	protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException e,
		HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return handleExceptionInternal(e, ProblemDetailFactory.of(ErrorCode.IMAGE_TOO_LARGE, null, List.of()), headers,
			ErrorCode.IMAGE_TOO_LARGE.status(), request);
	}

	// boundary 없음·잘린 본문처럼 multipart를 읽지 못한 경우. 처리하지 않으면 500이 된다
	@ExceptionHandler(MultipartException.class)
	ProblemDetail handleMultipart(MultipartException e, HttpServletRequest request) {
		log.warn("Multipart read failure: path={}", request.getRequestURI());
		return ProblemDetailFactory.of(ErrorCode.INVALID_INPUT, request.getRequestURI(), List.of());
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
		HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldError> errors = e.getBindingResult().getFieldErrors().stream()
			.map(f -> new FieldError(f.getField(),
				f.isBindingFailure() ? BINDING_FAILURE_REASON : f.getDefaultMessage()))
			.toList();
		return handleExceptionInternal(e, invalidInput(errors), headers, HttpStatus.BAD_REQUEST, request);
	}

	@Override
	protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException e,
		HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldError> errors = e.getParameterValidationResults().stream()
			.flatMap(r -> r.getResolvableErrors().stream()
				.map(err -> new FieldError(r.getMethodParameter().getParameterName(),
					err.getDefaultMessage())))
			.toList();
		return handleExceptionInternal(e, invalidInput(errors), headers, HttpStatus.BAD_REQUEST, request);
	}

	/** 프레임워크가 만든 ProblemDetail(JSON 파싱 실패, 405 등)에도 {@code errors}와 400의 {@code code}를 채운다. */
	@Override
	protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
		HttpStatusCode statusCode, WebRequest request) {
		if (body instanceof ProblemDetail pd) {
			if (pd.getProperties() == null || !pd.getProperties().containsKey("errors")) {
				pd.setProperty("errors", List.of());
			}
			if (statusCode.value() == 400 && !pd.getProperties().containsKey("code")) {
				pd.setProperty("code", ErrorCode.INVALID_INPUT.name());
				pd.setDetail(ErrorCode.INVALID_INPUT.message());
			}
		}
		return super.createResponseEntity(body, headers, statusCode, request);
	}

	private static ProblemDetail invalidInput(List<FieldError> errors) {
		return ProblemDetailFactory.of(ErrorCode.INVALID_INPUT, null, errors);
	}
}
