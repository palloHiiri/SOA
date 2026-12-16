package com.fuzis.railbooking.fleet;

import com.fuzis.railbooking.common.CommonConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import(CommonConfiguration.class)
public class FleetServiceApplication extends SpringBootServletInitializer {

  public static void main(String[] args) {
    SpringApplication.run(FleetServiceApplication.class, args);
  }

  @Override
  protected SpringApplicationBuilder configure(
    SpringApplicationBuilder application
  ) {
    return application.sources(FleetServiceApplication.class);
  }
}
