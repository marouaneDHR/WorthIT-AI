package org.example.worthit_ai.marketplace;

import java.net.URI;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("worthit.marketplace")
public record MarketplaceProperties(
        @NotNull @Valid Provider soldgraph,
        @NotNull @Valid Provider compsapi
) {
    public record Provider(@NotNull URI baseUrl, String apiKey) {
        @Override
        public String toString() {
            return "Provider[baseUrl=" + baseUrl + "]";
        }
    }
}
