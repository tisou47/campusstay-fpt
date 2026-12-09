package vn.edu.fpt.campusstay;

import org.springframework.boot.SpringApplication;

public class TestCampusstayApplication {

	public static void main(String[] args) {
		SpringApplication.from(CampusstayApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
