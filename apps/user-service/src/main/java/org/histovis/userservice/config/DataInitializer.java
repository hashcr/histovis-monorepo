package org.histovis.userservice.config;

import lombok.extern.slf4j.Slf4j;
import org.histovis.userservice.model.User;
import org.histovis.userservice.repository.UserRepository;
import org.histovis.userservice.utils.PasswordUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(name = "SEED_USERS", havingValue = "true")
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${SEED_EMAIL}")
    private String seedEmail;

    @Value("${SEED_PASSWORD}")
    private String seedPassword;

    public DataInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seedRootAdmin(seedEmail, "Ashuin", "Sharma");
        seedDefaultPasswordUser("cristel.rojas@ucr.ac.cr",        "Cristel",   "Rojas",            true);
        seedDefaultPasswordUser("juan.porras@ucr.ac.cr",          "Juan",      "Porras Peñaranda", true);
        seedDefaultPasswordUser("joseluis.quiros@ucr.ac.cr",      "Jose Luis", "Quirós",           false);
        seedDefaultPasswordUser("oscar.moraduran@ucr.ac.cr",      "Oscar",     "Mora Durán",       false);
        seedDefaultPasswordUser("danielgutiear@ucr.ac.cr",        "Daniel",    "Gutiérrez",        false);
        seedDefaultPasswordUser("gustavo.lopezherrera@ucr.ac.cr", "Gustavo",   "López Herrera",    false);
        seedDefaultPasswordUser("alexandra.martinez@ucr.ac.cr",   "Alexandra", "Martinez Porras",  false);
    }

    private void seedRootAdmin(String email, String firstName, String lastName) {
        if (userRepository.findByUsernameIgnoreCase(email).isEmpty()) {
            User u = new User();
            u.setUsername(email);
            u.setFirstName(firstName);
            u.setLastName(lastName);
            u.setPassword(passwordEncoder.encode(seedPassword));
            u.setAdmin(true);
            u.setActive(true);
            u.setMustChangePassword(false);
            userRepository.save(u);
            log.info("Seeded root admin user: {}", email);
        }
    }

    private void seedDefaultPasswordUser(String email, String firstName, String lastName, boolean isAdmin) {
        if (userRepository.findByUsernameIgnoreCase(email).isEmpty()) {
            String defaultPwd = PasswordUtils.defaultPasswordForEmail(email);
            User u = new User();
            u.setUsername(email);
            u.setFirstName(firstName);
            u.setLastName(lastName);
            u.setPassword(passwordEncoder.encode(defaultPwd));
            u.setAdmin(isAdmin);
            u.setActive(true);
            u.setMustChangePassword(true);
            userRepository.save(u);
            log.info("Seeded user with default password: {} (isAdmin={})", email, isAdmin);
        }
    }
}
