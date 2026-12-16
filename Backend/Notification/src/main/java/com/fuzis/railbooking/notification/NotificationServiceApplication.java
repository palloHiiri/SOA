package com.fuzis.railbooking.notification;

import com.fuzis.railbooking.common.CommonConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@Import(CommonConfiguration.class)
@EnableScheduling
public class NotificationServiceApplication extends SpringBootServletInitializer {
    public static void main(String[] args) { SpringApplication.run(NotificationServiceApplication.class, args); }
    @Override protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) { return builder.sources(NotificationServiceApplication.class); }
}
