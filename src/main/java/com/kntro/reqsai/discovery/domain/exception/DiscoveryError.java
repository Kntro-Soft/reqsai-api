package com.kntro.reqsai.discovery.domain.exception;

import com.kntro.reqsai.shared.domain.exception.ErrorCatalog;
import org.springframework.http.HttpStatus;

/**
 * Error codes owned by the Requirement Discovery bounded context. Mapped to RFC 9457 {@code ProblemDetail}
 * by the shared {@code GlobalExceptionHandler}. Only the codes used by the current slices are defined;
 * more are added as their use cases land.
 */
public enum DiscoveryError implements ErrorCatalog {

    DUPLICATE_USER_STORY(HttpStatus.CONFLICT),
    INVALID_SESSION_STATUS(HttpStatus.UNPROCESSABLE_CONTENT),
    RECORDING_CONSENT_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT),
    INVALID_STORY_STATUS(HttpStatus.UNPROCESSABLE_CONTENT),
    REQUIREMENT_GENERATION_FAILED(HttpStatus.UNPROCESSABLE_CONTENT),
    SESSION_NOT_FOUND(HttpStatus.NOT_FOUND),
    USER_STORY_NOT_FOUND(HttpStatus.NOT_FOUND),
    ACCEPTANCE_CRITERION_NOT_FOUND(HttpStatus.NOT_FOUND),
    STORY_QUALITY_NOT_EVALUATED(HttpStatus.NOT_FOUND),
    SUGGESTION_NOT_FOUND(HttpStatus.NOT_FOUND),
    SUGGESTION_ALREADY_RESOLVED(HttpStatus.CONFLICT),
    EDGE_CASE_WITHOUT_TARGET(HttpStatus.UNPROCESSABLE_CONTENT),
    SESSION_ACCESS_DENIED(HttpStatus.FORBIDDEN),
    AUDIO_NOT_PURGEABLE(HttpStatus.UNPROCESSABLE_CONTENT),
    SESSION_ALREADY_ACTIVE(HttpStatus.CONFLICT),
    SHARE_LINK_UNAVAILABLE(HttpStatus.NOT_FOUND),
    SHARE_LINK_READ_ONLY(HttpStatus.FORBIDDEN),
    SPEAKER_NOT_FOUND(HttpStatus.NOT_FOUND),
    CODE_REPOSITORY_NOT_READY(HttpStatus.CONFLICT),
    CODE_VERIFICATION_FAILED(HttpStatus.UNPROCESSABLE_CONTENT),
    IMPROVEMENT_PENDING_VALUES(HttpStatus.UNPROCESSABLE_CONTENT),
    SESSION_NOT_FINISHED(HttpStatus.UNPROCESSABLE_CONTENT),
    TRANSCRIPT_SEGMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
    PROJECT_NOT_FOUND(HttpStatus.NOT_FOUND),
    NO_APPROVED_STORIES(HttpStatus.UNPROCESSABLE_CONTENT),
    STORY_WITHOUT_CRITERIA(HttpStatus.UNPROCESSABLE_CONTENT),
    SESSION_WITHOUT_CONTENT(HttpStatus.UNPROCESSABLE_CONTENT);

    private final HttpStatus status;

    DiscoveryError(HttpStatus status) {
        this.status = status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }
}
