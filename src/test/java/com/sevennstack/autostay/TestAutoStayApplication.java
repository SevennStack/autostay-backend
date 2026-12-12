package com.sevennstack.autostay;

import org.springframework.boot.SpringApplication;

public class TestAutoStayApplication {

	public static void main(String[] args) {
		SpringApplication.from(AutoStayApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
