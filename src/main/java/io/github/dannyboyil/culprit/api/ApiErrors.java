package io.github.dannyboyil.culprit.api;

import io.github.dannyboyil.culprit.api.TriageService.BadInputException;
import io.github.dannyboyil.culprit.api.TriageService.TriagerDownException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Errors as RFC 9457 problem details. Apart from the controller because an upload above the limit
 * fails before a controller is chosen, and ahead of Spring's own handler, which would answer first.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ApiErrors {

  @ExceptionHandler
  ProblemDetail badInput(BadInputException e) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail refused(DemoPolicy.Refused e) {
    return ProblemDetail.forStatusAndDetail(e.status(), e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail tooLarge(MaxUploadSizeExceededException e) {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.CONTENT_TOO_LARGE, "The upload is too large; the limit is 5 MB");
  }

  @ExceptionHandler
  ProblemDetail triagerDown(TriagerDownException e) {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.BAD_GATEWAY, "The model did not answer. Try again in a minute.");
  }
}
