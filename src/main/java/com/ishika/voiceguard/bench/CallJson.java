package com.ishika.voiceguard.bench;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Turn;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Writes a {@link Call} as one JSONL input line, with a fixed key order. */
public final class CallJson {

	private static final ObjectMapper MAPPER = JsonMapper.builder().build();

	private CallJson() {
	}

	public static String toJsonLine(Call call) {
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("call_id", call.callId());
		json.put("start_time", DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(call.startTime()));
		List<Map<String, String>> turns = new ArrayList<>(call.turns().size());
		for (Turn turn : call.turns()) {
			Map<String, String> turnJson = new LinkedHashMap<>();
			turnJson.put("speaker", turn.speaker().name().toLowerCase(Locale.ROOT));
			turnJson.put("text", turn.text());
			turns.add(turnJson);
		}
		json.put("turns", turns);
		return MAPPER.writeValueAsString(json);
	}

}
