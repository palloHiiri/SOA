package com.fuzis.railbooking.common;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

@Configuration
@ComponentScan(basePackages = {
    "com.fuzis.railbooking.common.config",
    "com.fuzis.railbooking.common.utils"
})
public class CommonConfiguration {
}
