package ca.montreal.mesmorize;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Starts the Mesmorize API. Startup data is seeded by {@link ca.montreal.mesmorize.configuration.DataSeeder} and,
 * with the {@code dev} profile, {@link ca.montreal.mesmorize.configuration.DevDataSeeder}.
 */
@SpringBootApplication
@OpenAPIDefinition(info = @Info(title = "Mesmorize API", version = "v1"))
public class MesmorizeApplication {

    public static void main(String[] args) {
        SpringApplication.run(MesmorizeApplication.class, args);
    }
}
