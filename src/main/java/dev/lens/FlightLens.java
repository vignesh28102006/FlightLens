package dev.lens;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@SpringBootApplication
public class FlightLens {
    public static void main(String[] args) { SpringApplication.run(FlightLens.class,args); }

    @Bean InMemoryUserDetailsManager users(@Value("${LENS_PASSWORD}") String password) {
        if(password.length()<16) throw new IllegalArgumentException("Use at least 16 characters");
        return new InMemoryUserDetailsManager(User.withUsername("analyst")
            .password("{bcrypt}"+new BCryptPasswordEncoder().encode(password)).roles("ANALYST").build());
    }

    @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(r -> r.anyRequest().authenticated())
            .formLogin(f -> f.permitAll()).build();
    }
}
