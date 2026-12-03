package com.hms.exception;

import com.hms.dto.ApiErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Audit 2.4: every error the API returns has one shape, {success:false, code, error, message,
 * requestId, errors?}. A new handler returning the older ApiResponse or a bare map fails here.
 */
class OneErrorShapeTest {

    @Test
    void everyGlobalHandlerAnswersWithApiErrorResponse() {
        List<String> offenders = Arrays.stream(GlobalExceptionHandler.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(ExceptionHandler.class))
                .filter(m -> !returnsApiErrorResponse(m))
                .map(Method::getName)
                .toList();
        assertThat(offenders).as("handlers not using ApiErrorResponse").isEmpty();
    }

    @Test
    void validationErrorsCarryAMessageAsWellAsTheFieldMap() {
        ApiErrorResponse body = ApiErrorResponse.of(ErrorCode.VALIDATION_ERROR, "Name is required",
                java.util.Map.of("name", "Name is required"), "req-1");
        assertThat(body.success()).isFalse();
        assertThat(body.error()).isEqualTo("Name is required");
        assertThat(body.errors()).containsEntry("name", "Name is required");
        assertThat(body.code()).isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    @Test
    void aRoleRefusalCaughtAtAControllerIs403NotA500() {
        ResponseEntity<Object> res = com.hms.util.ApiErrors.handle(
                new org.springframework.security.access.AccessDeniedException("Only the admin may do this"));
        assertThat(res.getStatusCode().value()).isEqualTo(403);
        assertThat(((ApiErrorResponse) res.getBody()).error()).isEqualTo("Only the admin may do this");
    }

    private static boolean returnsApiErrorResponse(Method m) {
        if (!(m.getGenericReturnType() instanceof ParameterizedType pt)) return false;
        return pt.getRawType() == ResponseEntity.class && pt.getActualTypeArguments()[0] == ApiErrorResponse.class;
    }
}
