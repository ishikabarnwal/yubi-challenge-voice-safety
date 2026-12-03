package com.ishika.voiceguard.rules;

import java.util.List;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Violation;

/**
 * A compliance rule. Implementations are stateless and thread-safe: everything they need
 * is prepared in the constructor, so {@link #check(Call)} can run concurrently.
 * <p>
 * Every violation's {@code turnIndex} is an index into {@code call.turns()} and its
 * {@code evidence} is an exact substring of that turn's text. A rule reports at most one
 * violation per turn.
 */
public interface Rule {

	String id();

	Severity severity();

	List<Violation> check(Call call);

}
