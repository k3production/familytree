package com.id.k3.familytree;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FamilytreeApplication {

	public static void main(String[] args) {
		SpringApplication.run(FamilytreeApplication.class, args);
	}

}
