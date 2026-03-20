package com.ticketing.hub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class EventTicketingApplication {

    public static void main(String[] args) {
        SpringApplication.run(EventTicketingApplication.class, args);
    }
}
