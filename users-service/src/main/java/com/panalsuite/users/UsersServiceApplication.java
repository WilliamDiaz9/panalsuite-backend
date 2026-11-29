package com.panalsuite.users;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

// ============================================================
// MICROSERVICIO DE USUARIOS (puerto 8081) - modelo CSR
// Responsabilidad: usuarios, roles y login.
// Orden de lectura: ENUM, MODEL, REQUEST/RESPONSE, REPOSITORY,
// SERVICE, CONTROLLER, ERRORES, DATOS INICIALES.
// ============================================================

@SpringBootApplication
public class UsersServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(UsersServiceApplication.class, args);
    }
}

// ------------------------------------------------------------
// ENUM (mismos valores que model/Role.kt de la app)
// ------------------------------------------------------------
enum Role {
    REQUESTER, RESOLVER, SUPERVISOR, ADMIN
}

// ------------------------------------------------------------
// MODEL: tabla "users"
// ------------------------------------------------------------
@Entity
@Table(name = "users")
class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String username;

    @Column(nullable = false, length = 60)
    private String password;

    @Column(nullable = false, length = 80)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    AppUser() {
    }

    AppUser(String username, String password, String fullName, Role role) {
        this.username = username;
        this.password = password;
        this.fullName = fullName;
        this.role = role;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPassword() { return password; }
    public String getFullName() { return fullName; }
    public Role getRole() { return role; }
}

// ------------------------------------------------------------
// REQUEST / RESPONSE
// ------------------------------------------------------------
record LoginRequest(
        @NotBlank(message = "El usuario es obligatorio") String username,
        @NotBlank(message = "La clave es obligatoria") String password) {
}

// La clave NUNCA sale del servidor. Se envia vacia porque el modelo User
// de la app Android tiene el campo password.
record UserResponse(Long id, String username, String password, String fullName, Role role) {

    static UserResponse from(AppUser user) {
        return new UserResponse(user.getId(), user.getUsername(), "",
                user.getFullName(), user.getRole());
    }
}

// ------------------------------------------------------------
// REPOSITORY
// ------------------------------------------------------------
interface UserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsername(String username);

    List<AppUser> findByRole(Role role);
}

// ------------------------------------------------------------
// SERVICE
// ------------------------------------------------------------
@Service
class UserService {

    private final UserRepository users;

    UserService(UserRepository users) {
        this.users = users;
    }

    UserResponse login(LoginRequest request) {
        AppUser user = users.findByUsername(request.username())
                .filter(found -> found.getPassword().equals(request.password()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Credenciales incorrectas"));
        return UserResponse.from(user);
    }

    List<UserResponse> findAll(Role role) {
        List<AppUser> found = role == null ? users.findAll(Sort.by("id")) : users.findByRole(role);
        return found.stream().map(UserResponse::from).toList();
    }

    UserResponse findById(Long id) {
        AppUser user = users.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado: " + id));
        return UserResponse.from(user);
    }
}

// ------------------------------------------------------------
// CONTROLLER
// ------------------------------------------------------------
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final UserService service;

    AuthController(UserService service) {
        this.service = service;
    }

    // POST /api/auth/login
    @PostMapping("/login")
    UserResponse login(@Valid @RequestBody LoginRequest request) {
        return service.login(request);
    }
}

@RestController
@RequestMapping("/api/users")
class UserController {

    private final UserService service;

    UserController(UserService service) {
        this.service = service;
    }

    // GET /api/users  o  GET /api/users?role=RESOLVER
    @GetMapping
    List<UserResponse> getAll(@RequestParam(required = false) Role role) {
        return service.findAll(role);
    }

    // GET /api/users/4   (lo usa tambien el microservicio de tickets)
    @GetMapping("/{id}")
    UserResponse getById(@PathVariable Long id) {
        return service.findById(id);
    }
}

// ------------------------------------------------------------
// ERRORES
// ------------------------------------------------------------
@RestControllerAdvice
class ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(error -> errors.put(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.badRequest().body(errors);
    }
}

// ------------------------------------------------------------
// DATOS INICIALES: los de SampleData.kt (solo si la BD esta vacia)
// ------------------------------------------------------------
@Component
class DataSeeder implements CommandLineRunner {

    private final UserRepository users;

    DataSeeder(UserRepository users) {
        this.users = users;
    }

    @Override
    public void run(String... args) {
        if (users.count() == 0) {
            // El orden importa: los ids quedan 1, 2, 3, 4 como en la app
            users.save(new AppUser("benjamin", "1234", "Benjamin Parra", Role.REQUESTER));
            users.save(new AppUser("joaquin", "1234", "Joaquin Diaz", Role.RESOLVER));
            users.save(new AppUser("alexis", "1234", "Alexis Encalada", Role.SUPERVISOR));
            users.save(new AppUser("axel", "1234", "Axel Contreras", Role.ADMIN));
        }
    }
}
