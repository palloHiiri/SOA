package com.fuzis.railbooking.templator.controller;

import com.fuzis.railbooking.templator.entity.TicketDocument;
import com.fuzis.railbooking.templator.service.TemplateDocumentService;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/api/v1/documents")
public class InternalDocumentController {
    private final TemplateDocumentService documents;
    public InternalDocumentController(TemplateDocumentService documents) { this.documents = documents; }

    @GetMapping(value = "/{documentId}", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> get(@PathVariable UUID documentId) {
        TicketDocument document = documents.get(documentId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentLength(document.getContent().length);
        headers.setContentDisposition(ContentDisposition.attachment().filename(document.getFileName()).build());
        headers.setCacheControl("private, no-store");
        return ResponseEntity.ok().headers(headers).body(document.getContent());
    }
}
