package com.ishika.voiceguard.api;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import com.ishika.voiceguard.config.AuditSettings;
import com.ishika.voiceguard.engine.AuditEngine;
import com.ishika.voiceguard.io.JsonlCallReader;
import com.ishika.voiceguard.io.ParsedLine;
import com.ishika.voiceguard.model.CallReport;

/**
 * Reads JSONL with {@link JsonlCallReader}, audits it with {@link AuditEngine} and builds
 * the summary. Malformed lines are not errors: they come back as QUARANTINE reports.
 */
@Service
public class AuditService {

	static final String SAMPLE_RESOURCE = "samples/sample_calls.jsonl";

	private final AuditEngine engine;

	private final AuditSettings settings;

	private final JsonlCallReader reader = new JsonlCallReader();

	public AuditService(AuditEngine engine, AuditSettings settings) {
		this.engine = engine;
		this.settings = settings;
	}

	public AuditResponse audit(String jsonl) {
		if (jsonl == null || jsonl.isBlank()) {
			throw new BadRequestException("request body is empty");
		}
		long lines = jsonl.lines().filter(line -> !line.isBlank()).count();
		if (lines > this.settings.maxLines()) {
			throw new PayloadTooLargeException(
					"input has " + lines + " lines, the limit is " + this.settings.maxLines());
		}
		List<ParsedLine> parsed = this.reader.read(jsonl);
		List<CallReport> reports = this.engine.auditAll(parsed, this.settings.threads());
		return new AuditResponse(this.engine.summarize(reports), reports);
	}

	/**
	 * Reads a raw request body as UTF-8, rejecting it with 413 when it is larger than
	 * {@code voiceguard.max-body-bytes}. The declared Content-Length is checked first, so an
	 * oversized body is refused without reading it; when there is no Content-Length
	 * ({@code declaredLength < 0}) at most one byte over the limit is read.
	 */
	public String readBody(InputStream in, long declaredLength) throws IOException {
		return readLimited(in, declaredLength, this.settings.maxBodyBytes());
	}

	static String readLimited(InputStream in, long declaredLength, int maxBytes) throws IOException {
		if (declaredLength > maxBytes) {
			throw new PayloadTooLargeException("request body is larger than " + maxBytes + " bytes");
		}
		byte[] bytes = in.readNBytes(maxBytes + 1);
		if (bytes.length > maxBytes) {
			throw new PayloadTooLargeException("request body is larger than " + maxBytes + " bytes");
		}
		return new String(bytes, StandardCharsets.UTF_8);
	}

	public String sample() {
		try {
			return new ClassPathResource(SAMPLE_RESOURCE).getContentAsString(StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			throw new UncheckedIOException("could not read " + SAMPLE_RESOURCE, ex);
		}
	}

}
