package com.ishika.voiceguard.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Audit endpoints. The body is read as bytes (up to {@code voiceguard.max-body-bytes}) and
 * decoded as UTF-8, so Hindi text is kept exactly whatever charset the client declares.
 */
@RestController
@RequestMapping("/api")
public class AuditController {

	static final String NDJSON = "application/x-ndjson";

	private final AuditService service;

	public AuditController(AuditService service) {
		this.service = service;
	}

	@PostMapping(path = "/audit", consumes = { MediaType.TEXT_PLAIN_VALUE, NDJSON },
			produces = MediaType.APPLICATION_JSON_VALUE)
	public AuditResponse audit(HttpServletRequest request) throws IOException {
		return this.service.audit(this.service.readBody(request.getInputStream(), request.getContentLengthLong()));
	}

	@PostMapping(path = "/audit/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
			produces = MediaType.APPLICATION_JSON_VALUE)
	public AuditResponse auditFile(@RequestParam("file") MultipartFile file) throws IOException {
		return this.service.audit(new String(file.getBytes(), StandardCharsets.UTF_8));
	}

	@GetMapping(path = "/sample", produces = "text/plain;charset=UTF-8")
	public String sample() {
		return this.service.sample();
	}

}
