package com.fuzis.railbooking.rating;

import com.fuzis.railbooking.common.CommonConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import(CommonConfiguration.class)
public class RatingServiceApplication extends SpringBootServletInitializer {
    public static void main(String[] args) {
        SpringApplication.run(RatingServiceApplication.class, args);
    }

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder application) {
        return application.sources(RatingServiceApplication.class);
    }
}
