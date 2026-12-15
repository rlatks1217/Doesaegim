package com.doesaegim;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class DoesaegimApplication {

	public static void main(String[] args) {
		SpringApplication app = new SpringApplication(DoesaegimApplication.class);
		app.setHeadless(false); // java.awt.Desktop으로 휴지통을 쓰려면 필요하다
		app.run(args);
	}

}
