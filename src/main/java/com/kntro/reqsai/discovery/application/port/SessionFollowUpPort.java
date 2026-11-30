package com.kntro.reqsai.discovery.application.port;

/**
 * Output port for the AI that writes the follow-up of a meeting (F5): a summary, the decisions and the open
 * questions, ready for the analyst to review and send to the client. It only writes: nothing it returns is stored
 * and nothing is sent anywhere. Like the other AI ports, an implementation follows
 * {@code reqsai.ai.generation.provider}.
 * <p>
 * The conversation is private to the client: an implementation must never write the transcript, the summary or any
 * text of the meeting to a log, only counts.
 */
public interface SessionFollowUpPort {

    /** Returns {@code true} if the underlying AI model is configured and reachable. */
    boolean isAvailable();

    /**
     * Writes the follow-up of the meeting, in the language of the request.
     *
     * @throws UnparseableGenerationException when the model replied with something that is not the contract
     */
    SessionFollowUpResult write(SessionFollowUpRequest request);
}
