package com.fuzis.railbooking.common.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.cloud.consul.serviceregistry.ConsulRegistration;
import org.springframework.cloud.consul.serviceregistry.ConsulServiceRegistry;

@Component
@Profile("tomcat")
public class ConsulExternalTomcatRegistration {
    private static final Logger log = LoggerFactory.getLogger(ConsulExternalTomcatRegistration.class);

    private final ConsulServiceRegistry serviceRegistry;
    private final ConsulRegistration registration;
    private boolean registered;

    public ConsulExternalTomcatRegistration(
            ConsulServiceRegistry serviceRegistry,
            ConsulRegistration registration) {
        this.serviceRegistry = serviceRegistry;
        this.registration = registration;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void register() {
        serviceRegistry.register(registration);
        registered = true;
        log.info("Registered ready service '{}' in Consul from external Tomcat", registration.getService().getName());
    }

    @EventListener(ContextClosedEvent.class)
    public void deregister() {
        if (!registered) {
            return;
        }

        serviceRegistry.deregister(registration);
        registered = false;
        log.info("Deregistered service '{}' from Consul", registration.getService().getName());
    }
}
