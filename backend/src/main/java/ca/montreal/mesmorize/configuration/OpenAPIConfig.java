package ca.montreal.mesmorize.configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.Arrays;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration of the OpenAPI document that Swagger UI shows
 */
@Configuration
public class OpenAPIConfig {

    private static final String AUTH_TAG = "Auth API";

    /**
     * Describes the API. Logging in and out are handled by Spring Security filters rather than controllers, so their
     * endpoints are described here.
     *
     * @return the OpenAPI document
     */
    @Bean
    public OpenAPI springShopOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Mesmorize API")
                        .description("A Mermerizing way to Memorize!")
                        .version("v0.0.1")
                        .license(new License().name("Apache 2.0").url("http://springdoc.org")))
                .externalDocs(new ExternalDocumentation()
                        .description("Mesmorize Wiki Documentation")
                        .url("https://github.com/sjavaheri/Mesmorize/wiki"))
                .components(new Components()
                        .addSecuritySchemes(
                                "bearerAuth",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT"))
                        // browsers log in with POST /api/auth/login, and then send the session cookie by themselves
                        .addSecuritySchemes(
                                "sessionCookie",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.COOKIE)
                                        .name("SESSION")))
                .security(Arrays.asList(
                        new SecurityRequirement().addList("sessionCookie"),
                        new SecurityRequirement().addList("bearerAuth")))
                .path(SecurityConfiguration.LOGIN_URL, new PathItem().post(loginOperation()))
                .path(SecurityConfiguration.LOGOUT_URL, new PathItem().post(logoutOperation()));
    }

    private static Operation loginOperation() {
        ObjectSchema credentials = new ObjectSchema();
        credentials.addProperty("username", new StringSchema());
        credentials.addProperty("password", new StringSchema().format("password"));
        credentials.setRequired(List.of("username", "password"));

        return new Operation()
                .tags(List.of(AUTH_TAG))
                .summary("Log in")
                .description("Checks the username and password, and starts a session: the response sets the session"
                        + " cookie and a new XSRF-TOKEN cookie. The username is not case sensitive. Like every POST,"
                        + " it needs the CSRF token, so call GET /api/auth/csrf first")
                .security(List.of())
                .requestBody(new RequestBody()
                        .required(true)
                        .content(new Content()
                                .addMediaType(
                                        "application/x-www-form-urlencoded", new MediaType().schema(credentials))))
                .responses(new ApiResponses()
                        .addApiResponse("204", new ApiResponse().description("Logged in"))
                        .addApiResponse("401", new ApiResponse().description("Wrong username or password"))
                        .addApiResponse("403", new ApiResponse().description("The CSRF token is missing or wrong"))
                        .addApiResponse(
                                "429",
                                new ApiResponse()
                                        .description("Too many failed logins for this username or from this address."
                                                + " The Retry-After header says how many seconds to wait")));
    }

    private static Operation logoutOperation() {
        return new Operation()
                .tags(List.of(AUTH_TAG))
                .summary("Log out")
                .description("Ends the session on the server. Over HTTPS the response also tells the browser to delete"
                        + " this site's cookies, cache and storage (Clear-Site-Data)")
                .responses(new ApiResponses()
                        .addApiResponse("204", new ApiResponse().description("Logged out"))
                        .addApiResponse("403", new ApiResponse().description("The CSRF token is missing or wrong")));
    }
}
