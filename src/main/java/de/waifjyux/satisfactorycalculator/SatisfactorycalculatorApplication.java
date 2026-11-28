package de.waifjyux.satisfactorycalculator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling // Maintenance reads its file every 30 seconds
public class SatisfactorycalculatorApplication {

	public static void main(String[] args) {
		SpringApplication.run(SatisfactorycalculatorApplication.class, args);
	}

}
