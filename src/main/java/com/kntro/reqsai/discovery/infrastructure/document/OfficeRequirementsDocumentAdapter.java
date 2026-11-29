package com.kntro.reqsai.discovery.infrastructure.document;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocumentPort;
import com.kntro.reqsai.shared.domain.exception.CommonError;
import com.kntro.reqsai.shared.domain.exception.InfrastructureException;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * {@link RequirementsDocumentPort} backed by Apache POI (Word {@code .docx}) and Apache PDFBox (PDF). The
 * document is written in memory: the use case caps how many stories it carries.
 */
@Component
public class OfficeRequirementsDocumentAdapter implements RequirementsDocumentPort {

    @Override
    public byte[] render(RequirementsDocument document, Format format) {
        try {
            return switch (format) {
                case DOCX -> DocxRequirementsDocumentRenderer.render(document);
                case PDF -> PdfRequirementsDocumentRenderer.render(document);
            };
        } catch (IOException e) {
            throw new InfrastructureException(CommonError.INTERNAL_ERROR,
                    "The requirements document could not be written as " + format, e);
        }
    }
}
