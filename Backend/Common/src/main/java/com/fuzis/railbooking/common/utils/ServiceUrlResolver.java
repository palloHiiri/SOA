package com.fuzis.railbooking.common.utils;

import java.net.URI;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ServiceUrlResolver {
    private final LoadBalancerClient loadBalancerClient;

    public ServiceUrlResolver(LoadBalancerClient loadBalancerClient) {
        this.loadBalancerClient = loadBalancerClient;
    }

    public URI resolve(String serviceId, String path) {
        ServiceInstance instance = loadBalancerClient.choose(serviceId);
        if (instance == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "No healthy instances found for service " + serviceId);
        }

        String contextPath = instance.getMetadata().getOrDefault("contextPath", "").trim();
        if (contextPath.equals("/")) {
            contextPath = "";
        }
        if (!contextPath.isEmpty() && (!contextPath.startsWith("/") || contextPath.contains("//")
                || contextPath.contains("?") || contextPath.contains("#"))) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Invalid contextPath metadata for service " + serviceId);
        }

        if (contextPath.length() > 1 && contextPath.endsWith("/")) {
            contextPath = contextPath.substring(0, contextPath.length() - 1);
        }

        String requestPath = path.startsWith("/") ? path : "/" + path;
        String baseUrl = instance.getUri().toString().replaceAll("/+$", "");
        return URI.create(baseUrl + contextPath + requestPath);
    }
}
