package com.projectpos;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Profiles;

@SpringBootApplication
public class PosMvpApplication {


	public static void main(String[] args) {

		ConfigurableApplicationContext context =
				SpringApplication.run(PosMvpApplication.class, args);

		if (context.getEnvironment()
				.acceptsProfiles(Profiles.of("bootstrap"))) {

			int exitCode = SpringApplication.exit(context);

			System.exit(exitCode);
		}
	}


}
