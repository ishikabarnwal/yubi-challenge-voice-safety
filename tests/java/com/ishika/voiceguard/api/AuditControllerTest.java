package com.ishika.voiceguard.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.ishika.voiceguard.policy.PolicyLoader;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = { "voiceguard.max-lines=20", "voiceguard.max-body-bytes=10000" })
@AutoConfigureMockMvc
class AuditControllerTest {

	private static final int MAX_LINES = 20;

	private static final int MAX_BODY_BYTES = 10000;

	private final ObjectMapper mapper = JsonMapper.builder().build();

	@Autowired
	private MockMvc mockMvc;

	// ---- helpers -------------------------------------------------------------------

	private static String resource(String path) throws IOException {
		try (InputStream in = AuditControllerTest.class.getClassLoader().getResourceAsStream(path)) {
			assertThat(in).as(path).isNotNull();
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static String sample() throws IOException {
		return resource(AuditService.SAMPLE_RESOURCE);
	}

	private JsonNode auditRaw(String body) throws Exception {
		String json = mockMvc.perform(post("/api/audit").contentType(MediaType.TEXT_PLAIN).content(body))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
		return mapper.readTree(json);
	}

	// ---- sample audit --------------------------------------------------------------

	@Test
	void sampleFileGivesExpectedVerdictForEveryCall() throws Exception {
		String sample = sample();
		JsonNode expected = mapper.readTree(resource("expected_verdicts.json"));

		JsonNode response = auditRaw(sample);
		JsonNode reports = response.get("reports");

		long nonBlankLines = sample.lines().filter(line -> !line.isBlank()).count();
		assertThat(reports.size()).isEqualTo((int) nonBlankLines);
		assertThat(response.get("summary").get("total_calls").intValue()).isEqualTo((int) nonBlankLines);

		Map<String, String> actual = new HashMap<>();
		for (JsonNode report : reports) {
			actual.put(report.get("call_id").stringValue(), report.get("verdict").stringValue());
		}
		Map<String, String> wanted = new HashMap<>();
		for (String callId : expected.propertyNames()) {
			wanted.put(callId, expected.get(callId).stringValue());
		}
		assertThat(actual).isEqualTo(wanted);
	}

	@Test
	void sampleResultsCoverEveryRule() throws Exception {
		JsonNode reports = auditRaw(sample()).get("reports");

		Set<String> ruleIds = new HashSet<>();
		for (JsonNode report : reports) {
			for (JsonNode violation : report.get("violations")) {
				ruleIds.add(violation.get("rule_id").stringValue());
			}
		}
		assertThat(ruleIds).containsExactlyInAnyOrderElementsOf(PolicyLoader.RULE_IDS);
	}

	@Test
	void ndjsonContentTypeIsAccepted() throws Exception {
		mockMvc.perform(post("/api/audit").contentType("application/x-ndjson").content(sample()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.reports.length()").value(16));
	}

	@Test
	void malformedLinesComeBackAsQuarantineNotAsError() throws Exception {
		JsonNode reports = auditRaw("this is not json\n{\"call_id\":\"x\"}\n").get("reports");

		assertThat(reports.size()).isEqualTo(2);
		for (JsonNode report : reports) {
			assertThat(report.get("verdict").stringValue()).isEqualTo("QUARANTINE");
			assertThat(report.get("quarantine_reason").stringValue()).isNotBlank();
		}
	}

	@Test
	void multipartUploadGivesSameResultAsRawBody() throws Exception {
		byte[] bytes = sample().getBytes(StandardCharsets.UTF_8);
		MockMultipartFile file = new MockMultipartFile("file", "sample_calls.jsonl", "application/x-ndjson", bytes);

		String json = mockMvc.perform(multipart("/api/audit/file").file(file))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);

		assertThat(mapper.readTree(json)).isEqualTo(auditRaw(sample()));
	}

	// ---- errors --------------------------------------------------------------------

	@Test
	void emptyBodyIs400WithJsonError() throws Exception {
		mockMvc.perform(post("/api/audit").contentType(MediaType.TEXT_PLAIN).content(""))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.error").isNotEmpty());
	}

	@Test
	void blankBodyIs400WithJsonError() throws Exception {
		mockMvc.perform(post("/api/audit").contentType(MediaType.TEXT_PLAIN).content("  \n\t\n  "))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400));
	}

	@Test
	void emptyUploadedFileIs400() throws Exception {
		MockMultipartFile empty = new MockMultipartFile("file", "empty.jsonl", "application/x-ndjson", new byte[0]);

		mockMvc.perform(multipart("/api/audit/file").file(empty))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400));
	}

	@Test
	void moreLinesThanTheLimitIs413WithJsonError() throws Exception {
		String line = "{\"call_id\":\"c\",\"start_time\":\"2026-01-15T10:30:00Z\",\"turns\":[{\"speaker\":\"agent\",\"text\":\"hi\"}]}\n";

		mockMvc.perform(post("/api/audit").contentType(MediaType.TEXT_PLAIN).content(line.repeat(MAX_LINES + 1)))
			.andExpect(status().isPayloadTooLarge())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.status").value(413))
			.andExpect(jsonPath("$.error").isNotEmpty());
	}

	@Test
	void bodyOverTheByteLimitIs413WithJsonError() throws Exception {
		String body = "x".repeat(MAX_BODY_BYTES + 1);

		mockMvc.perform(post("/api/audit").contentType(MediaType.TEXT_PLAIN).content(body))
			.andExpect(status().isPayloadTooLarge())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.status").value(413))
			.andExpect(jsonPath("$.error").isNotEmpty());
	}

	@Test
	void byteLimitIsAlsoEnforcedWithoutContentLength() throws Exception {
		byte[] atLimit = "a".repeat(10).getBytes(StandardCharsets.UTF_8);
		byte[] overLimit = "a".repeat(11).getBytes(StandardCharsets.UTF_8);

		assertThat(AuditService.readLimited(new ByteArrayInputStream(atLimit), -1, 10)).hasSize(10);
		assertThatThrownBy(() -> AuditService.readLimited(new ByteArrayInputStream(overLimit), -1, 10))
			.isInstanceOf(PayloadTooLargeException.class);
	}

	@Test
	void exactlyTheLimitIsAccepted() throws Exception {
		String line = "{\"call_id\":\"c\",\"start_time\":\"2026-01-15T10:30:00Z\",\"turns\":[{\"speaker\":\"agent\",\"text\":\"hi\"}]}\n";

		assertThat(auditRaw(line.repeat(MAX_LINES)).get("reports").size()).isEqualTo(MAX_LINES);
	}

	@Test
	void errorBodyNeverContainsAStackTrace() throws Exception {
		String body = mockMvc.perform(post("/api/audit").contentType(MediaType.TEXT_PLAIN).content(""))
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);

		assertThat(mapper.readTree(body).propertyNames()).containsExactlyInAnyOrder("error", "status");
		assertThat(body).doesNotContain("Exception").doesNotContain("\tat ");
	}

	// ---- policy and sample ---------------------------------------------------------

	@Test
	void policyEndpointListsTenRules() throws Exception {
		mockMvc.perform(get("/api/policy"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.policy_version").value("1.0.0"))
			.andExpect(jsonPath("$.rules.length()").value(10))
			.andExpect(jsonPath("$.rules[0].rule_id").value("AI_DISCLOSURE"))
			.andExpect(jsonPath("$.rules[0].severity").value("HIGH"))
			.andExpect(jsonPath("$.rules[0].enabled").value(true));
	}

	@Test
	void sampleEndpointReturnsTheSampleAsText() throws Exception {
		String body = mockMvc.perform(get("/api/sample"))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);

		assertThat(body).isNotBlank().isEqualTo(sample());
	}

}
