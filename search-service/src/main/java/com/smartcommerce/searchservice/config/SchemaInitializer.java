package com.smartcommerce.searchservice.config;

import com.smartcommerce.searchservice.repository.SearchRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SchemaInitializer {

    @Bean
    public CommandLineRunner initSearchSchema(SearchRepository searchRepository) {
        return args -> searchRepository.initializeSchema();
    }
}
