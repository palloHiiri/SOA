package com.fuzis.railbooking.booking.config;

import io.nats.client.Connection;
import io.nats.client.Nats;
import io.nats.client.Options;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NatsConfiguration {
    @Bean(destroyMethod = "close")
    Connection natsConnection(@Value("${booking.nats.url}") String url) throws IOException, InterruptedException {
        Options options = new Options.Builder()
            .server(url)
            .maxReconnects(-1)
            .build();
        return Nats.connect(options);
    }
}
