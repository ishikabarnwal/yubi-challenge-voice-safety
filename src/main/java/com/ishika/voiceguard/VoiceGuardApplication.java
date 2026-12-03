package com.ishika.voiceguard;

import java.nio.file.Path;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.ishika.voiceguard.cli.Cli;

@SpringBootApplication
public class VoiceGuardApplication {

	/**
	 * With a CLI command (audit, generate, evaluate, benchmark, demo) as the first argument,
	 * runs it in plain Java without starting Spring and exits with its code. Otherwise
	 * starts the web server.
	 */
	public static void main(String[] args) {
		if (Cli.isCommand(args)) {
			System.exit(new Cli(Path.of("out"), System.out, System.err).run(args));
		}
		SpringApplication.run(VoiceGuardApplication.class, args);
	}

}
