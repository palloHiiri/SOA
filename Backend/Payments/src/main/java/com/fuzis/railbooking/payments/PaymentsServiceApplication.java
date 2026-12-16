package com.fuzis.railbooking.payments;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.context.annotation.Import;
import com.fuzis.railbooking.common.CommonConfiguration;

@SpringBootApplication
@Import(CommonConfiguration.class)
@EnableScheduling
public class PaymentsServiceApplication extends SpringBootServletInitializer {
    public static void main(String[] args) { SpringApplication.run(PaymentsServiceApplication.class, args); }
    @Override protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) { return builder.sources(PaymentsServiceApplication.class); }
}
