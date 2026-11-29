package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.service.SessionCoverageCalculator;
import com.kntro.reqsai.discovery.domain.model.SpeakerRoster;

/**
 * The coverage of a session plus the roster that names the speakers of the
 * uncovered segments.
 */
public record SessionCoverage(SessionCoverageCalculator.Coverage coverage, SpeakerRoster roster) {
}
