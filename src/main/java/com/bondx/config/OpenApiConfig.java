package com.bondx.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI bondxOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("BondX — High-Precision Bond Pricing Engine API")
                        .version("1.0.0")
                        .description("Deterministic fixed-income valuation, day-count, cash-flow schedule, "
                                + "YTM root-finding, sensitivity, market data, and price elasticity APIs.")
                        .contact(new Contact().name("V Jaya Naga Adithya (VIT-AP | 23BCE9371)")));
    }
}
