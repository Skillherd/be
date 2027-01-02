package com.skillherdbe.domain.alarm.controller;

import com.skillherdbe.domain.alarm.service.AlarmSseService;
import com.skillherdbe.global.exception.CustomException;
import com.skillherdbe.global.exception.ErrorCode;
import com.skillherdbe.global.response.GlobalResponse;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequiredArgsConstructor
public class AlarmSseController implements AlarmSseControllerDocs {

    private final AlarmSseService alarmSseService;

    @Override
    public ResponseEntity<SseEmitter> subscribe(Long memberId, Instant expiresAt) {
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .cacheControl(CacheControl.noStore())
                .body(alarmSseService.subscribe(memberId, expiresAt));
    }

    @ExceptionHandler(CustomException.class)
    public ResponseEntity<GlobalResponse<Void>> handleSubscriptionFailure(CustomException exception) {
        ErrorCode errorCode = exception.getErrorCode();
        ResponseEntity.BodyBuilder response = ResponseEntity.status(errorCode.getStatus())
                .contentType(MediaType.APPLICATION_JSON);
        if (errorCode.getStatus() == HttpStatus.UNAUTHORIZED) {
            response.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        return response.body(GlobalResponse.error(errorCode));
    }
}
