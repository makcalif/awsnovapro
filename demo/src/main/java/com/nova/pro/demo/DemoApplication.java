package com.nova.pro.demo;

import com.nova.pro.demo.service.NovaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class DemoApplication implements CommandLineRunner {

    @Autowired
    NovaService novaService;

	public static void main(String[] args) {
		SpringApplication.run(DemoApplication.class, args);
	}


    @Override
    public void run(String... args) throws Exception {
        novaService.analyzeImageForHatefulContent("nova-pro-mk", "image-sample-nova-1.png", "owner");
    }
}
