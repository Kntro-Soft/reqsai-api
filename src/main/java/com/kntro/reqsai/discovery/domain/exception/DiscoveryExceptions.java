package com.kntro.reqsai.discovery.domain.exception;

import com.kntro.reqsai.discovery.domain.model.SessionStatus;
import com.kntro.reqsai.discovery.domain.model.SuggestionStatus;
import com.kntro.reqsai.shared.domain.exception.DomainException;
import com.kntro.reqsai.shared.domain.exception.EntityNotFoundException;

import java.util.List;
import java.util.Locale;

/**
 * Factory for Requirement Discovery domain exceptions — the context-specific counterpart of the shared
 * {@code Exceptions} and a mirror of {@code WorkspaceExceptions}.
 */
public final class DiscoveryExceptions {

    private DiscoveryExceptions() {
        throw new UnsupportedOperationException("Utility class - do not instantiate");
    }

    public static DomainException duplicateUserStory(double similarity) {
        // Format with Locale.ROOT so the decimal separator is always a dot: the client parses this
        // similarity out of the ProblemDetail `detail` expecting "0.87", and a comma-decimal JVM locale
        // would otherwise make it read the score as 0 (0%) on the duplicate-story surface.
        return new DomainException(DiscoveryError.DUPLICATE_USER_STORY,
                String.format(Locale.ROOT, "A near-duplicate user story already exists (similarity %.2f)", similarity));
    }

    public static EntityNotFoundException sessionNotFound(java.util.UUID id) {
        return new EntityNotFoundException(DiscoveryError.SESSION_NOT_FOUND,
                "Discovery session '%s' not found".formatted(id));
    }

    public static EntityNotFoundException userStoryNotFound(java.util.UUID id) {
        return new EntityNotFoundException(DiscoveryError.USER_STORY_NOT_FOUND,
                "User story '%s' not found".formatted(id));
    }

    public static EntityNotFoundException acceptanceCriterionNotFound(java.util.UUID id) {
        return new EntityNotFoundException(DiscoveryError.ACCEPTANCE_CRITERION_NOT_FOUND,
                "Acceptance criterion '%s' not found on this story".formatted(id));
    }

    public static EntityNotFoundException storyQualityNotEvaluated(java.util.UUID storyId) {
        return new EntityNotFoundException(DiscoveryError.STORY_QUALITY_NOT_EVALUATED,
                "User story '%s' has not been quality-evaluated yet".formatted(storyId));
    }

    /** The session is still being captured or processed, so its transcript is not complete yet. */
    public static DomainException sessionNotFinished(java.util.UUID id, SessionStatus status) {
        return new DomainException(DiscoveryError.SESSION_NOT_FINISHED,
                "Session '%s' is %s: it must finish before this can be done".formatted(id, status));
    }

    public static EntityNotFoundException transcriptSegmentNotFound(java.util.UUID sessionId, int sequence) {
        return new EntityNotFoundException(DiscoveryError.TRANSCRIPT_SEGMENT_NOT_FOUND,
                "Segment %d of session '%s' not found".formatted(sequence, sessionId));
    }

    public static EntityNotFoundException projectNotFound(java.util.UUID id) {
        return new EntityNotFoundException(DiscoveryError.PROJECT_NOT_FOUND, "Project '%s' not found".formatted(id));
    }

    /** The project has no approved story to put in a requirements document. */
    public static DomainException noApprovedStories(java.util.UUID projectId) {
        return new DomainException(DiscoveryError.NO_APPROVED_STORIES,
                "Project '%s' has no approved stories to export".formatted(projectId));
    }

    /** A story has no acceptance criteria, so there is nothing to derive test cases from. */
    public static DomainException storyWithoutCriteria(java.util.UUID storyId) {
        return new DomainException(DiscoveryError.STORY_WITHOUT_CRITERIA,
                "User story '%s' has no acceptance criteria: add some before asking for test cases".formatted(storyId));
    }

    /** No story of the project has acceptance criteria to derive test cases from. */
    public static DomainException noTestCases() {
        return new DomainException(DiscoveryError.STORY_WITHOUT_CRITERIA,
                "No story of the project has acceptance criteria to derive test cases from");
    }

    /** The session has no transcript, so there is nothing to summarize. */
    public static DomainException sessionWithoutContent(java.util.UUID sessionId) {
        return new DomainException(DiscoveryError.SESSION_WITHOUT_CONTENT,
                "Session '%s' has no transcript: there is nothing to summarize".formatted(sessionId));
    }

    public static DomainException requirementGenerationFailed(String reason) {
        return new DomainException(DiscoveryError.REQUIREMENT_GENERATION_FAILED,
                "Requirement generation failed: " + reason);
    }

    public static EntityNotFoundException suggestionNotFound(java.util.UUID id) {
        return new EntityNotFoundException(DiscoveryError.SUGGESTION_NOT_FOUND,
                "Suggestion '%s' not found".formatted(id));
    }

    public static DomainException suggestionAlreadyResolved(java.util.UUID id, SuggestionStatus status) {
        return new DomainException(DiscoveryError.SUGGESTION_ALREADY_RESOLVED,
                "Suggestion '%s' is already %s".formatted(id, status));
    }

    /** The project has no connected repository that is indexed and can be searched. */
    public static DomainException codeRepositoryNotReady(java.util.UUID projectId) {
        return new DomainException(DiscoveryError.CODE_REPOSITORY_NOT_READY,
                "Project '%s' has no indexed repository to verify against".formatted(projectId));
    }

    public static DomainException codeVerificationFailed(String reason) {
        return new DomainException(DiscoveryError.CODE_VERIFICATION_FAILED,
                "The verification in the code failed: " + reason);
    }

    /** An improved story was applied while some pending-value placeholders were still in its text. */
    public static DomainException improvementPendingValues(List<String> tokens) {
        return new DomainException(DiscoveryError.IMPROVEMENT_PENDING_VALUES,
                "The improved story still has %d pending value(s) to fill in before it can be applied: %s"
                        .formatted(tokens.size(), String.join(", ", tokens)));
    }

    public static DomainException edgeCaseWithoutTarget(java.util.UUID id) {
        return new DomainException(DiscoveryError.EDGE_CASE_WITHOUT_TARGET,
                ("Edge-case suggestion '%s' has no resolvable target story; assign a target story (edit "
                        + "it or accept it as a new story explicitly) before accepting it as an edge case")
                        .formatted(id));
    }

    public static DomainException sessionAccessDenied(java.util.UUID sessionId, java.util.UUID userId) {
        return new DomainException(DiscoveryError.SESSION_ACCESS_DENIED,
                "User '%s' may not stream audio into session '%s'".formatted(userId, sessionId));
    }

    public static DomainException sessionAlreadyActive(java.util.UUID projectId, java.util.UUID activeSessionId) {
        return new DomainException(DiscoveryError.SESSION_ALREADY_ACTIVE,
                "Project '%s' already has an active session '%s' (RECORDING or PAUSED); stop it before starting another"
                        .formatted(projectId, activeSessionId));
    }

    /** Unknown, revoked or expired share link: one answer for all, so a visitor learns nothing more. */
    public static EntityNotFoundException shareLinkUnavailable() {
        return new EntityNotFoundException(DiscoveryError.SHARE_LINK_UNAVAILABLE, "This share link is not available");
    }

    /** A spectator link cannot decide: the visitor may look but not accept, dismiss, approve or reject. */
    public static DomainException shareLinkReadOnly() {
        return new DomainException(DiscoveryError.SHARE_LINK_READ_ONLY, "This share link is read only");
    }

    public static EntityNotFoundException speakerNotFound(java.util.UUID sessionId, String speakerLabel) {
        return new EntityNotFoundException(DiscoveryError.SPEAKER_NOT_FOUND,
                "Speaker '%s' did not speak in discovery session '%s'".formatted(speakerLabel, sessionId));
    }
}
