package com.example.thermora_core;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ThermoraCoreApplication {

	public static void main(String[] args) {
		SpringApplication.run(ThermoraCoreApplication.class, args);
	}

}
