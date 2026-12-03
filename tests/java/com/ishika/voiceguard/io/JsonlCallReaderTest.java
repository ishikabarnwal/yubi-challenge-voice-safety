package com.ishika.voiceguard.io;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.CallReport;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Speaker;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Verdict;
import com.ishika.voiceguard.model.Violation;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class JsonlCallReaderTest {

	private static final String VALID = """
			{"call_id":"c1","start_time":"2026-01-15T10:30:00+05:30","turns":[{"speaker":"agent","text":"Hello"},{"speaker":"customer","text":"Hi"}]}""";

	private final JsonlCallReader reader = new JsonlCallReader();

	private ParsedLine single(String line) {
		List<ParsedLine> results = reader.read(line);
		assertThat(results).hasSize(1);
		return results.get(0);
	}

	private ParsedLine.Quarantined quarantined(String line) {
		ParsedLine result = single(line);
		assertThat(result).isInstanceOf(ParsedLine.Quarantined.class);
		return (ParsedLine.Quarantined) result;
	}

	private static String withTurns(String turnsJson) {
		return "{\"call_id\":\"c1\",\"start_time\":\"2026-01-15T10:30:00Z\",\"turns\":" + turnsJson + "}";
	}

	@Test
	void validLineParsesIntoCall() {
		ParsedLine result = single(VALID);

		assertThat(result).isInstanceOf(ParsedLine.Valid.class);
		ParsedLine.Valid valid = (ParsedLine.Valid) result;
		assertThat(valid.lineNumber()).isEqualTo(1);
		Call call = valid.call();
		assertThat(call.callId()).isEqualTo("c1");
		assertThat(call.startTime())
			.isEqualTo(OffsetDateTime.of(2026, 1, 15, 10, 30, 0, 0, ZoneOffset.ofHoursMinutes(5, 30)));
		assertThat(call.turns()).containsExactly(new Turn(Speaker.AGENT, "Hello"), new Turn(Speaker.CUSTOMER, "Hi"));
	}

	@Test
	void speakerIsCaseInsensitiveAndUnknownFieldsAreIgnored() {
		ParsedLine result = single("""
				{"call_id":"c1","start_time":"2026-01-15T10:30:00Z","extra":{"x":1},"turns":[{"speaker":"AGENT","text":"a","lang":"en"},{"speaker":"Customer","text":"b"}]}""");

		assertThat(result).isInstanceOf(ParsedLine.Valid.class);
		assertThat(((ParsedLine.Valid) result).call().turns()).extracting(Turn::speaker)
			.containsExactly(Speaker.AGENT, Speaker.CUSTOMER);
	}

	@Test
	void callTurnsAreUnmodifiable() {
		Call call = ((ParsedLine.Valid) single(VALID)).call();

		assertThat(call.turns()).isUnmodifiable();
	}

	@Test
	void quarantinesInvalidJson() {
		ParsedLine.Quarantined q = quarantined("{\"call_id\":\"c1\",");

		assertThat(q.lineNumber()).isEqualTo(1);
		assertThat(q.callId()).isEqualTo("line-1");
		assertThat(q.reason()).isEqualTo("invalid JSON");
	}

	@Test
	void quarantinesNonObjectJson() {
		ParsedLine.Quarantined q = quarantined("[1,2,3]");

		assertThat(q.callId()).isEqualTo("line-1");
		assertThat(q.reason()).isEqualTo("line is not a JSON object");
	}

	@Test
	void quarantinesMissingCallId() {
		ParsedLine.Quarantined q = quarantined(
				"{\"start_time\":\"2026-01-15T10:30:00Z\",\"turns\":[{\"speaker\":\"agent\",\"text\":\"a\"}]}");

		assertThat(q.callId()).isEqualTo("line-1");
		assertThat(q.reason()).isEqualTo("call_id must be a non-blank string");
	}

	@Test
	void quarantinesBlankCallId() {
		ParsedLine.Quarantined q = quarantined(
				"{\"call_id\":\"   \",\"start_time\":\"2026-01-15T10:30:00Z\",\"turns\":[{\"speaker\":\"agent\",\"text\":\"a\"}]}");

		assertThat(q.callId()).isEqualTo("line-1");
		assertThat(q.reason()).isEqualTo("call_id must be a non-blank string");
	}

	@Test
	void quarantinesNonStringCallId() {
		ParsedLine.Quarantined q = quarantined(
				"{\"call_id\":42,\"start_time\":\"2026-01-15T10:30:00Z\",\"turns\":[{\"speaker\":\"agent\",\"text\":\"a\"}]}");

		assertThat(q.callId()).isEqualTo("line-1");
		assertThat(q.reason()).isEqualTo("call_id must be a non-blank string");
	}

	@Test
	void quarantinesMissingStartTime() {
		ParsedLine.Quarantined q = quarantined("{\"call_id\":\"c1\",\"turns\":[{\"speaker\":\"agent\",\"text\":\"a\"}]}");

		assertThat(q.callId()).isEqualTo("c1");
		assertThat(q.reason()).isEqualTo("start_time must be ISO-8601 with offset");
	}

	@Test
	void quarantinesStartTimeWithoutOffset() {
		ParsedLine.Quarantined q = quarantined(
				"{\"call_id\":\"c1\",\"start_time\":\"2026-01-15T10:30:00\",\"turns\":[{\"speaker\":\"agent\",\"text\":\"a\"}]}");

		assertThat(q.callId()).isEqualTo("c1");
		assertThat(q.reason()).isEqualTo("start_time must be ISO-8601 with offset");
	}

	@Test
	void quarantinesMissingTurns() {
		ParsedLine.Quarantined q = quarantined("{\"call_id\":\"c1\",\"start_time\":\"2026-01-15T10:30:00Z\"}");

		assertThat(q.callId()).isEqualTo("c1");
		assertThat(q.reason()).isEqualTo("turns must be a non-empty array");
	}

	@Test
	void quarantinesTurnsNotArray() {
		ParsedLine.Quarantined q = quarantined(withTurns("{\"speaker\":\"agent\",\"text\":\"a\"}"));

		assertThat(q.reason()).isEqualTo("turns must be a non-empty array");
	}

	@Test
	void quarantinesEmptyTurns() {
		ParsedLine.Quarantined q = quarantined(withTurns("[]"));

		assertThat(q.reason()).isEqualTo("turns must be a non-empty array");
	}

	@Test
	void quarantinesInvalidSpeaker() {
		ParsedLine.Quarantined q = quarantined(
				withTurns("[{\"speaker\":\"agent\",\"text\":\"a\"},{\"speaker\":\"bot\",\"text\":\"b\"}]"));

		assertThat(q.callId()).isEqualTo("c1");
		assertThat(q.reason()).isEqualTo("turn 1: speaker must be 'agent' or 'customer'");
	}

	@Test
	void quarantinesMissingText() {
		ParsedLine.Quarantined q = quarantined(withTurns("[{\"speaker\":\"agent\"}]"));

		assertThat(q.callId()).isEqualTo("c1");
		assertThat(q.reason()).isEqualTo("turn 0: text must be a string");
	}

	@Test
	void quarantinesNonStringText() {
		ParsedLine.Quarantined q = quarantined(withTurns("[{\"speaker\":\"agent\",\"text\":123}]"));

		assertThat(q.reason()).isEqualTo("turn 0: text must be a string");
	}

	@Test
	void blankLinesAreSkippedAndLineNumbersStayCorrect() {
		String input = "\n" + VALID + "\n   \n\t\n" + "not json" + "\n\n";

		List<ParsedLine> results = reader.read(input);

		assertThat(results).hasSize(2);
		assertThat(results.get(0)).isInstanceOf(ParsedLine.Valid.class);
		assertThat(results.get(0).lineNumber()).isEqualTo(2);
		assertThat(results.get(1)).isInstanceOf(ParsedLine.Quarantined.class);
		assertThat(results.get(1).lineNumber()).isEqualTo(5);
		assertThat(((ParsedLine.Quarantined) results.get(1)).callId()).isEqualTo("line-5");
	}

	@Test
	void mixedFileOfTenLinesGivesTenResultsInOrder() {
		List<String> lines = List.of(
				VALID.replace("\"c1\"", "\"m1\""),
				"{broken",
				VALID.replace("\"c1\"", "\"m3\""),
				"\"just a string\"",
				"{\"call_id\":\"m5\",\"turns\":[{\"speaker\":\"agent\",\"text\":\"a\"}]}",
				VALID.replace("\"c1\"", "\"m6\""),
				"{\"call_id\":\"m7\",\"start_time\":\"2026-01-15T10:30:00Z\",\"turns\":[]}",
				VALID.replace("\"c1\"", "\"m8\""),
				"{\"call_id\":\"m9\",\"start_time\":\"2026-01-15T10:30:00Z\",\"turns\":[{\"speaker\":\"x\",\"text\":\"a\"}]}",
				VALID.replace("\"c1\"", "\"m10\""));

		List<ParsedLine> results = reader.read(String.join("\n", lines));

		assertThat(results).hasSize(10);
		assertThat(results).extracting(ParsedLine::lineNumber).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
		assertThat(results).extracting(JsonlCallReaderTest::idOf)
			.containsExactly("m1", "line-2", "m3", "line-4", "m5", "m6", "m7", "m8", "m9", "m10");
		assertThat(results).extracting(r -> r instanceof ParsedLine.Valid)
			.containsExactly(true, false, true, false, false, true, false, true, false, true);
	}

	@Test
	void crlfLineEndingsAreHandled() {
		String input = VALID + "\r\n\r\n" + VALID.replace("\"c1\"", "\"c2\"") + "\r\n";

		List<ParsedLine> results = reader.read(input);

		assertThat(results).hasSize(2);
		assertThat(results).allMatch(r -> r instanceof ParsedLine.Valid);
		assertThat(results).extracting(ParsedLine::lineNumber).containsExactly(1, 3);
		assertThat(results).extracting(JsonlCallReaderTest::idOf).containsExactly("c1", "c2");
	}

	@Test
	void hindiTextIsPreservedExactly() {
		String hindi = "नमस्ते, आपका खाता सुरक्षित है।";
		String line = withTurns("[{\"speaker\":\"agent\",\"text\":\"" + hindi + "\"}]");
		Reader utf8 = new InputStreamReader(new ByteArrayInputStream(line.getBytes(StandardCharsets.UTF_8)),
				StandardCharsets.UTF_8);

		List<ParsedLine> results = reader.read(utf8);

		assertThat(results).hasSize(1);
		Call call = ((ParsedLine.Valid) results.get(0)).call();
		assertThat(call.turns().get(0).text()).isEqualTo(hindi);
	}

	@Test
	void duplicateCallIdsAreKeptAsSeparateEntries() {
		List<ParsedLine> results = reader.read(VALID + "\n" + VALID);

		assertThat(results).hasSize(2);
		assertThat(results).allMatch(r -> r instanceof ParsedLine.Valid);
		assertThat(results).extracting(JsonlCallReaderTest::idOf).containsExactly("c1", "c1");
		assertThat(results).extracting(ParsedLine::lineNumber).containsExactly(1, 2);
	}

	@Test
	void callReportSerialisesWithSnakeCaseFieldNames() {
		ObjectMapper mapper = JsonMapper.builder().build();
		CallReport report = new CallReport(3, "c1", Verdict.FAIL, 80,
				List.of(new Violation("R1", Severity.HIGH, 2, 4, 12, "evidence", "message")), null, List.of("R9"));

		JsonNode json = mapper.readTree(mapper.writeValueAsString(report));

		assertThat(json.propertyNames()).containsExactlyInAnyOrder("line_number", "call_id", "verdict",
				"risk_score", "violations", "quarantine_reason", "rule_errors");
		assertThat(json.get("line_number").intValue()).isEqualTo(3);
		assertThat(json.get("call_id").stringValue()).isEqualTo("c1");
		assertThat(json.get("risk_score").intValue()).isEqualTo(80);
		assertThat(json.get("quarantine_reason").isNull()).isTrue();
		assertThat(json.get("rule_errors").get(0).stringValue()).isEqualTo("R9");
		assertThat(json.get("violations").get(0).propertyNames()).containsExactlyInAnyOrder("rule_id", "severity",
				"turn_index", "start", "end", "evidence", "message");
		assertThat(json.get("violations").get(0).get("turn_index").intValue()).isEqualTo(2);
		assertThat(json.get("violations").get(0).get("start").intValue()).isEqualTo(4);
		assertThat(json.get("violations").get(0).get("end").intValue()).isEqualTo(12);
	}

	private static String idOf(ParsedLine line) {
		return switch (line) {
			case ParsedLine.Valid v -> v.call().callId();
			case ParsedLine.Quarantined q -> q.callId();
		};
	}

}
