package cl.duoc.tickets.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;
import java.util.List;

/**
 * Seguridad del backend. Todos los endpoints quedan protegidos y se validan
 * con los tokens JWT que emite Azure AD B2C.
 *
 * Roles (custom claim creado en User attributes de Azure AD B2C):
 *   descarga -> solo puede usar GET /tickets/descargar
 *   gestion  -> puede usar el resto de los endpoints
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String ROL_DESCARGA = "ROLE_descarga";
    private static final String ROL_GESTION = "ROLE_gestion";

    private final String issuer;
    private final String jwksUri;
    private final String claimRol;

    public SecurityConfig(@Value("${azure.b2c.issuer}") String issuer,
                          @Value("${azure.b2c.jwks-uri}") String jwksUri,
                          @Value("${azure.b2c.claim-rol}") String claimRol) {
        this.issuer = issuer;
        this.jwksUri = jwksUri;
        this.claimRol = claimRol;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/tickets/descargar").hasAuthority(ROL_DESCARGA)
                .anyRequest().hasAuthority(ROL_GESTION))
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }

    /**
     * Valida la firma del token con las claves publicas de Azure AD B2C
     * (jwks_uri) y comprueba que el emisor sea el esperado (issuer).
     */
    @Bean
    public JwtDecoder jwtDecoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }

    /**
     * Convierte el custom claim del rol en una autoridad de Spring Security.
     * Por ejemplo, el claim con valor "gestion" pasa a ser ROLE_gestion.
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            String rol = jwt.getClaimAsString(claimRol);
            if (rol == null || rol.isBlank()) {
                return List.of();
            }
            Collection<GrantedAuthority> autoridades =
                    List.of(new SimpleGrantedAuthority("ROLE_" + rol.trim()));
            return autoridades;
        });
        return converter;
    }
}
