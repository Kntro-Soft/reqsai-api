package com.kntro.reqsai.discovery.application.handler;

/** The test cases of a project written to a file: its suggested name, media type and bytes. */
public record RenderedTestCases(String filename, String mediaType, byte[] content) {
}
