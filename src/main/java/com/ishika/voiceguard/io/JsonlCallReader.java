package com.ishika.voiceguard.io;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Speaker;
import com.ishika.voiceguard.model.Turn;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads calls from JSONL input, one call per line. Malformed lines are quarantined
 * instead of throwing, so one bad line never stops the rest of the file.
 */
public class JsonlCallReader {

	private final ObjectMapper mapper;

	public JsonlCallReader() {
		this.mapper = JsonMapper.builder()
			.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
			.build();
	}

	public List<ParsedLine> read(String content) {
		Objects.requireNonNull(content, "content");
		return read(new StringReader(content));
	}

	public List<ParsedLine> read(Reader input) {
		Objects.requireNonNull(input, "input");
		List<ParsedLine> results = new ArrayList<>();
		BufferedReader lines = (input instanceof BufferedReader br) ? br : new BufferedReader(input);
		try {
			String line;
			int lineNumber = 0;
			while ((line = lines.readLine()) != null) {
				lineNumber++;
				if (line.isBlank()) {
					continue;
				}
				results.add(parseLine(line, lineNumber));
			}
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		return results;
	}

	private ParsedLine parseLine(String line, int lineNumber) {
		String fallbackId = "line-" + lineNumber;

		JsonNode root;
		try {
			root = mapper.readTree(line);
		}
		catch (JacksonException ex) {
			return quarantine(lineNumber, fallbackId, "invalid JSON");
		}
		if (root == null || !root.isObject()) {
			return quarantine(lineNumber, fallbackId, "line is not a JSON object");
		}

		JsonNode callIdNode = root.get("call_id");
		if (callIdNode == null || !callIdNode.isString() || callIdNode.stringValue().isBlank()) {
			return quarantine(lineNumber, fallbackId, "call_id must be a non-blank string");
		}
		String callId = callIdNode.stringValue();

		OffsetDateTime startTime = parseStartTime(root.get("start_time"));
		if (startTime == null) {
			return quarantine(lineNumber, callId, "start_time must be ISO-8601 with offset");
		}

		JsonNode turnsNode = root.get("turns");
		if (turnsNode == null || !turnsNode.isArray() || turnsNode.size() == 0) {
			return quarantine(lineNumber, callId, "turns must be a non-empty array");
		}

		List<Turn> turns = new ArrayList<>(turnsNode.size());
		for (int i = 0; i < turnsNode.size(); i++) {
			JsonNode turnNode = turnsNode.get(i);
			if (!turnNode.isObject()) {
				return quarantine(lineNumber, callId, "turn " + i + " must be a JSON object");
			}
			Speaker speaker = parseSpeaker(turnNode.get("speaker"));
			if (speaker == null) {
				return quarantine(lineNumber, callId, "turn " + i + ": speaker must be 'agent' or 'customer'");
			}
			JsonNode textNode = turnNode.get("text");
			if (textNode == null || !textNode.isString()) {
				return quarantine(lineNumber, callId, "turn " + i + ": text must be a string");
			}
			turns.add(new Turn(speaker, textNode.stringValue()));
		}

		return new ParsedLine.Valid(lineNumber, new Call(callId, startTime, turns));
	}

	private static OffsetDateTime parseStartTime(JsonNode node) {
		if (node == null || !node.isString()) {
			return null;
		}
		try {
			return OffsetDateTime.parse(node.stringValue(), DateTimeFormatter.ISO_OFFSET_DATE_TIME);
		}
		catch (DateTimeParseException ex) {
			return null;
		}
	}

	private static Speaker parseSpeaker(JsonNode node) {
		if (node == null || !node.isString()) {
			return null;
		}
		return switch (node.stringValue().toLowerCase(Locale.ROOT)) {
			case "agent" -> Speaker.AGENT;
			case "customer" -> Speaker.CUSTOMER;
			default -> null;
		};
	}

	private static ParsedLine.Quarantined quarantine(int lineNumber, String callId, String reason) {
		return new ParsedLine.Quarantined(lineNumber, callId, reason);
	}

}
