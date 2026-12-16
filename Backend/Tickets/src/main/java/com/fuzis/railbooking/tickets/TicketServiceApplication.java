package com.fuzis.railbooking.tickets;

import com.fuzis.railbooking.common.CommonConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.context.annotation.Import;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;

@SpringBootApplication
@Import(CommonConfiguration.class)
public class TicketServiceApplication extends SpringBootServletInitializer {
    public static void main(String[] args) {
        SpringApplication.run(TicketServiceApplication.class, args);
    }

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder application) {
        return application.sources(TicketServiceApplication.class);
    }
}
