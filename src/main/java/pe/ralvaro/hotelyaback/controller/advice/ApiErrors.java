package pe.ralvaro.hotelyaback.controller.advice;

import java.util.Map;
import java.util.LinkedHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.ErrorResponse;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import pe.ralvaro.hotelyaback.dto.response.ErrorBody;
import pe.ralvaro.hotelyaback.exception.ApiFailure;

@RestControllerAdvice
public class ApiErrors {
    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorBody> unexpected(Exception exception) {
        if (exception instanceof ErrorResponse error && error.getStatusCode().value() < 500) {
            int status = error.getStatusCode().value();
            return ResponseEntity.status(status).body(new ErrorBody(
                    status == 404 ? "Recurso no encontrado." : "No pudimos completar la solicitud.", Map.of()));
        }
        log.error("Error no previsto al atender una solicitud", exception);
        return ResponseEntity.internalServerError().body(new ErrorBody(
                "No pudimos completar la operación. Inténtalo de nuevo.", Map.of()));
    }


    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorBody> validation(MethodArgumentNotValidException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (var error : exception.getBindingResult().getFieldErrors()) {
            String field = error.getField().replaceAll("\\[(\\d+)\\]", ".$1");
            fields.putIfAbsent(field, error.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(new ErrorBody("Revisa los campos indicados.", fields));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ErrorBody> methodValidation(HandlerMethodValidationException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (var result : exception.getParameterValidationResults()) {
            if (result instanceof ParameterErrors errors) {
                String prefix = result.getContainerIndex() == null ? "" : "stayCards." + result.getContainerIndex() + ".";
                for (var error : errors.getFieldErrors())
                    fields.putIfAbsent(prefix + error.getField().replaceAll("\\[(\\d+)\\]", ".$1"), error.getDefaultMessage());
            } else {
                for (var error : result.getResolvableErrors())
                    fields.putIfAbsent("stayCards", error.getDefaultMessage());
            }
        }
        return ResponseEntity.badRequest().body(new ErrorBody("Revisa los campos indicados.", fields));
    }

    @ExceptionHandler(ApiFailure.class)
    ResponseEntity<ErrorBody> failure(ApiFailure e) {
        return ResponseEntity.status(e.status).body(new ErrorBody(e.getMessage(), e.fields));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorBody> unreadable() {
        return ResponseEntity.badRequest().body(new ErrorBody("La solicitud contiene datos inválidos.", Map.of()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ErrorBody> conflict() {
        return ResponseEntity.status(409).body(new ErrorBody("Los datos entran en conflicto con un registro existente.", Map.of()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorBody> tooLarge() {
        return ResponseEntity.status(413).body(new ErrorBody("El archivo supera el tamaño permitido.", Map.of("file", "Máximo 10 MB por imagen y 100 MB por video.")));
    }
}
