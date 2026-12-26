package co.com.bspstore.sgip.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.time.Clock;

/**
 * Configuración central de Spring Security de la API.
 *
 * Define una API sin estado (no hay sesión HTTP): cada petición trae su token, en {@code Bearer <token>} o en la
 * cookie {@code sgip_sesion} con la cabecera {@code X-SGIP-Usuario}, y la cadena de filtros la autentica y autoriza antes de llegar a los
 * controladores del paquete {@code api}.
 *
 * Orden de los filtros propios: {@link FiltroSesion} (quién eres) → {@link FiltroCambioClave} (¿debes cambiar la
 * clave?) → {@link FiltroEmpresaActiva} (¿tu empresa puede escribir?). {@code @EnableMethodSecurity} activa las
 * anotaciones {@code @PreAuthorize} que los controladores usan para exigir rol.
 */
@Configuration
@EnableMethodSecurity
public class ConfiguracionSeguridad {

    /**
     * El reloj se inyecta en lugar de llamar a LocalDateTime.now() dentro
     * de la lógica. Es lo que permite comprobar la expiración de una
     * sesión en una prueba sin esperar media hora.
     */
    @Bean
    Clock reloj() {
        return Clock.systemDefaultZone();
    }

    /**
     * Un directorio de usuarios que no conoce a nadie.
     *
     * Parece inútil y no lo es: si no existe ningún UserDetailsService,
     * Spring Boot da por hecho que la aplicación todavía no configuró su
     * seguridad y crea un usuario en memoria con contraseña aleatoria,
     * que anuncia en el log en cada arranque. Aquí la autenticación la
     * resuelve FiltroSesion contra la tabla sesiones, de modo que ese
     * usuario sobra. Declararlo vacío es lo que hace que Boot se aparte.
     *
     * Hoy nadie podría usarlo porque httpBasic y formLogin están
     * deshabilitados. El problema es el día que alguien habilite
     * httpBasic para depurar y aparezca una credencial válida que no
     * está en la base de datos.
     */
    @Bean
    UserDetailsService directorioVacio() {
        return correo -> {
            throw new UsernameNotFoundException(correo);
        };
    }

    /**
     * Arma la cadena de filtros HTTP: sin CSRF ni sesión (la defensa contra CSRF es la cabecera
     * {@code X-SGIP-Usuario} que exige la cookie, sin CORS, más {@code SameSite=Strict}); el ingreso, el
     * registro, la salida y la recuperación (cinco {@code POST}) y las cuatro lecturas del catálogo público (cuatro {@code GET}) son públicos
     * y todo lo demás exige autenticación.
     * @return la cadena con los filtros de sesión, cambio de clave y empresa activa en ese orden
     */
    @Bean
    SecurityFilterChain cadena(HttpSecurity http, FiltroSesion filtroSesion,
                               FiltroCambioClave filtroCambioClave,
                               FiltroEmpresaActiva filtroEmpresaActiva) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                        // Quien registra su propio negocio todavía no tiene cuenta. Una ruta exacta, solo POST; el
                        // tope por origen lo pone ServicioRegistro.
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/registro").permitAll()
                        // La entrada con Google (ADR-0041): la configuración pública del botón, entrar y registrarse.
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/google").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/google/ingreso").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/registro/google").permitAll()
                        // Salir es público para poder borrar siempre la cookie, también con la sesión ya caducada;
                        // el controlador solo cierra la sesión si el filtro resolvió un token válido.
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").permitAll()
                        // La recuperación de la contraseña (RF-65) la pide quien no puede entrar.
                        // Dos rutas exactas, solo POST: nada de prefijos.
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/recuperacion").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/recuperacion/confirmar").permitAll()
                        // El catálogo público con código QR (plan Pro) se lee sin sesión: cuatro GET exactos, con las
                        // plantillas de RutasPublicasDelCatalogo, y nada de «/**». La clave del enlace es la
                        // credencial; la puerta de ServicioVitrina decide si el catálogo está disponible. Un POST
                        // a estas mismas rutas no coincide con ninguna regla y cae en «authenticated»: 401.
                        .requestMatchers(HttpMethod.GET, RutasPublicasDelCatalogo.VITRINA).permitAll()
                        .requestMatchers(HttpMethod.GET, RutasPublicasDelCatalogo.PRODUCTOS).permitAll()
                        .requestMatchers(HttpMethod.GET, RutasPublicasDelCatalogo.IMAGEN).permitAll()
                        .requestMatchers(HttpMethod.GET, RutasPublicasDelCatalogo.LOGO).permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(filtroSesion, UsernamePasswordAuthenticationFilter.class)
                // Después del de sesión y no antes: necesita saber quién
                // hace la petición, y eso lo pone aquel en el contexto.
                // La contraseña inicial se cambia antes que cualquier otra
                // cosa, y se exige aquí y no en la pantalla porque un
                // cliente que no sea la pantalla ignoraría la bandera.
                .addFilterAfter(filtroCambioClave, FiltroSesion.class)
                // El modo de consulta de la RN-15 se decide aquí, delante
                // de todos los controladores, porque el requisito dice
                // «toda operación de escritura» y una comprobación
                // repartida por los servicios se cumple solo en los que
                // alguien se acordó de tocar.
                .addFilterAfter(filtroEmpresaActiva, FiltroCambioClave.class)
                // Sin esto, una petición sin credenciales recibe 403. Para un
                // cliente la diferencia importa: 401 significa «identifícate»
                // y 403 significa «ya sé quién eres y aun así no puedes».
                .exceptionHandling(e -> e.authenticationEntryPoint(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .httpBasic(b -> b.disable())
                .formLogin(f -> f.disable())
                .build();
    }
}
