package com.kntro.reqsai.discovery.application.handler;

/** A requirements document written to a file: its suggested name, media type and bytes. */
public record RenderedRequirementsDocument(String filename, String mediaType, byte[] content) {
}
