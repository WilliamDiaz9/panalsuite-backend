package com.panalsuite.tickets;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import org.springframework.beans.factory.annotation.Value;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

// ============================================================
// MICROSERVICIO DE TICKETS (puerto 8082) - modelo CSR
// Responsabilidad: tickets, comentarios e historial.
// Para saber quien es un usuario y que rol tiene, le pregunta por HTTP
// al microservicio de usuarios (puerto 8081) mediante UserClient.
// Orden de lectura: ENUMS, MODEL, REQUESTS, CLIENTE DE USUARIOS,
// REPOSITORY, SERVICE, CONTROLLER, ERRORES, DATOS INICIALES.
// ============================================================

@SpringBootApplication
public class TicketsServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(TicketsServiceApplication.class, args);
    }
}

// ------------------------------------------------------------
// ENUMS (mismos valores que los de la app Android)
// ------------------------------------------------------------
enum Role {
    REQUESTER, RESOLVER, SUPERVISOR, ADMIN
}

enum Priority {
    LOW, MEDIUM, HIGH, CRITICAL
}

enum TicketStatus {
    OPEN("Abierto"),
    IN_PROGRESS("En curso"),
    ON_HOLD("En espera"),
    RESOLVED("Resuelto"),
    CLOSED("Cerrado");

    private final String label;

    TicketStatus(String label) {
        this.label = label;
    }

    String getLabel() {
        return label;
    }
}

// ------------------------------------------------------------
// MODEL: tablas "tickets", "ticket_comments" y "ticket_history"
// ------------------------------------------------------------
@Entity
@Table(name = "ticket_comments")
class TicketComment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long authorId;

    @Column(length = 500)
    private String text;

    private String createdAt;

    TicketComment() {
    }

    TicketComment(Long authorId, String text, String createdAt) {
        this.authorId = authorId;
        this.text = text;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getAuthorId() { return authorId; }
    public String getText() { return text; }
    public String getCreatedAt() { return createdAt; }
}

@Entity
@Table(name = "ticket_history")
class TicketHistoryEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long authorId;

    @Column(length = 200)
    private String action;

    private String createdAt;

    TicketHistoryEntry() {
    }

    TicketHistoryEntry(Long authorId, String action, String createdAt) {
        this.authorId = authorId;
        this.action = action;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getAuthorId() { return authorId; }
    public String getAction() { return action; }
    public String getCreatedAt() { return createdAt; }
}

@Entity
@Table(name = "tickets")
class Ticket {

    // Los ids parten en 101, igual que los tickets de ejemplo de la app
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ticket_seq")
    @SequenceGenerator(name = "ticket_seq", sequenceName = "ticket_seq",
            initialValue = 101, allocationSize = 1)
    private Long id;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(length = 500)
    private String description;

    private String flowType;
    private String category;

    @Enumerated(EnumType.STRING)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    private TicketStatus status;

    private String createdAt;
    private String updatedAt;
    private String branch;

    // Ids de usuario: viven en OTRO microservicio, por eso son solo numeros (sin clave foranea)
    private Long requesterId;
    private String team;
    private Long assigneeId;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "ticket_id")
    @OrderBy("id ASC")
    @Fetch(FetchMode.SUBSELECT)
    private List<TicketComment> comments = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "ticket_id")
    @OrderBy("id ASC")
    @Fetch(FetchMode.SUBSELECT)
    private List<TicketHistoryEntry> history = new ArrayList<>();

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getFlowType() { return flowType; }
    public void setFlowType(String flowType) { this.flowType = flowType; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public Priority getPriority() { return priority; }
    public void setPriority(Priority priority) { this.priority = priority; }
    public TicketStatus getStatus() { return status; }
    public void setStatus(TicketStatus status) { this.status = status; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
    public String getBranch() { return branch; }
    public void setBranch(String branch) { this.branch = branch; }
    public Long getRequesterId() { return requesterId; }
    public void setRequesterId(Long requesterId) { this.requesterId = requesterId; }
    public String getTeam() { return team; }
    public void setTeam(String team) { this.team = team; }
    public Long getAssigneeId() { return assigneeId; }
    public void setAssigneeId(Long assigneeId) { this.assigneeId = assigneeId; }
    public List<TicketComment> getComments() { return comments; }
    public List<TicketHistoryEntry> getHistory() { return history; }
}

// ------------------------------------------------------------
// REQUESTS: los JSON que envia la app Android
// ------------------------------------------------------------
record CreateTicketRequest(
        @NotBlank(message = "El titulo es obligatorio")
        @Size(min = 5, max = 100, message = "El titulo debe tener entre 5 y 100 caracteres")
        String title,
        @NotBlank(message = "La descripcion es obligatoria")
        @Size(min = 10, max = 500, message = "La descripcion debe tener entre 10 y 500 caracteres")
        String description,
        @NotBlank(message = "La categoria es obligatoria") String category,
        @NotNull(message = "La prioridad es obligatoria") Priority priority,
        @NotBlank(message = "La sucursal es obligatoria") String branch,
        @NotNull(message = "El solicitante es obligatorio") Long requesterId) {
}

record UpdateTicketRequest(
        @NotBlank(message = "El titulo es obligatorio")
        @Size(min = 5, max = 100, message = "El titulo debe tener entre 5 y 100 caracteres")
        String title,
        @NotBlank(message = "La descripcion es obligatoria")
        @Size(min = 10, max = 500, message = "La descripcion debe tener entre 10 y 500 caracteres")
        String description,
        @NotBlank(message = "La categoria es obligatoria") String category,
        @NotNull(message = "La prioridad es obligatoria") Priority priority,
        @NotBlank(message = "La sucursal es obligatoria") String branch) {
}

record StatusRequest(
        @NotNull(message = "El estado es obligatorio") TicketStatus status,
        @NotNull(message = "El autor es obligatorio") Long authorId) {
}

record AssignRequest(
        @NotNull(message = "El resolutor es obligatorio") Long assigneeId,
        @NotNull(message = "El autor es obligatorio") Long authorId) {
}

record CommentRequest(
        @NotBlank(message = "El comentario es obligatorio")
        @Size(max = 500, message = "El comentario no puede superar 500 caracteres")
        String text,
        @NotNull(message = "El autor es obligatorio") Long authorId) {
}

// ------------------------------------------------------------
// CLIENTE DE USUARIOS: este servicio llama por HTTP al de usuarios
// (comunicacion entre microservicios)
// ------------------------------------------------------------
@JsonIgnoreProperties(ignoreUnknown = true)
record UserDto(Long id, String username, String fullName, Role role) {
}

@Component
class UserClient {

    private final RestClient restClient;

    UserClient(@Value("${users.service.url}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    UserDto findById(Long id) {
        try {
            return restClient.get().uri("/api/users/{id}", id).retrieve().body(UserDto.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El usuario no existe: " + id);
        } catch (ResourceAccessException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "El servicio de usuarios no esta disponible");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Error al consultar el servicio de usuarios");
        }
    }
}

// ------------------------------------------------------------
// REPOSITORY
// ------------------------------------------------------------
interface TicketRepository extends JpaRepository<Ticket, Long> {
}

// ------------------------------------------------------------
// SERVICE: logica de negocio y permisos
// ------------------------------------------------------------
@Service
class TicketService {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final TicketRepository tickets;
    private final UserClient userClient;

    TicketService(TicketRepository tickets, UserClient userClient) {
        this.tickets = tickets;
        this.userClient = userClient;
    }

    List<Ticket> findAll(TicketStatus status, Long requesterId, Long assigneeId) {
        return tickets.findAll(Sort.by("id")).stream()
                .filter(t -> status == null || t.getStatus() == status)
                .filter(t -> requesterId == null || requesterId.equals(t.getRequesterId()))
                .filter(t -> assigneeId == null || assigneeId.equals(t.getAssigneeId()))
                .toList();
    }

    Ticket findById(Long id) {
        return tickets.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket no encontrado: " + id));
    }

    Ticket create(CreateTicketRequest request) {
        UserDto requester = userClient.findById(request.requesterId());
        String now = now();
        Ticket ticket = new Ticket();
        ticket.setTitle(request.title().trim());
        ticket.setDescription(request.description().trim());
        ticket.setFlowType("Soporte interno");
        ticket.setCategory(request.category());
        ticket.setPriority(request.priority());
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setCreatedAt(now);
        ticket.setUpdatedAt(now);
        ticket.setBranch(request.branch());
        ticket.setRequesterId(requester.id());
        ticket.setTeam("Soporte TI");
        ticket.setAssigneeId(null);
        ticket.getHistory().add(new TicketHistoryEntry(requester.id(), "Ticket creado", now));
        return tickets.save(ticket);
    }

    Ticket update(Long id, UpdateTicketRequest request) {
        Ticket ticket = findById(id);
        ticket.setTitle(request.title().trim());
        ticket.setDescription(request.description().trim());
        ticket.setCategory(request.category());
        ticket.setPriority(request.priority());
        ticket.setBranch(request.branch());
        ticket.setUpdatedAt(now());
        return tickets.save(ticket);
    }

    Ticket changeStatus(Long id, StatusRequest request) {
        Ticket ticket = findById(id);
        UserDto author = userClient.findById(request.authorId());
        String now = now();
        ticket.setStatus(request.status());
        ticket.setUpdatedAt(now);
        ticket.getHistory().add(new TicketHistoryEntry(
                author.id(), "Estado: " + request.status().getLabel(), now));
        return tickets.save(ticket);
    }

    Ticket assign(Long id, AssignRequest request) {
        Ticket ticket = findById(id);
        UserDto author = userClient.findById(request.authorId());
        UserDto assignee = userClient.findById(request.assigneeId());
        if (assignee.role() != Role.RESOLVER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Solo se puede asignar a un usuario con rol RESOLVER");
        }
        String now = now();
        ticket.setAssigneeId(assignee.id());
        if (ticket.getStatus() == TicketStatus.OPEN) {
            ticket.setStatus(TicketStatus.IN_PROGRESS);
        }
        ticket.setUpdatedAt(now);
        ticket.getHistory().add(new TicketHistoryEntry(
                author.id(), "Asignado a " + assignee.fullName(), now));
        return tickets.save(ticket);
    }

    Ticket addComment(Long id, CommentRequest request) {
        Ticket ticket = findById(id);
        UserDto author = userClient.findById(request.authorId());
        String now = now();
        ticket.setUpdatedAt(now);
        ticket.getComments().add(new TicketComment(author.id(), request.text().trim(), now));
        ticket.getHistory().add(new TicketHistoryEntry(author.id(), "Comentario agregado", now));
        return tickets.save(ticket);
    }

    // PERMISO: solo un ADMIN puede eliminar un ticket completo
    void delete(Long id, Long userId) {
        Ticket ticket = findById(id);
        UserDto user = userClient.findById(userId);
        if (user.role() != Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Solo un ADMIN puede eliminar tickets");
        }
        tickets.delete(ticket);
    }

    // PERMISO: ADMIN y SUPERVISOR pueden eliminar cualquier comentario;
    // los demas roles solo los comentarios que escribieron ellos
    Ticket deleteComment(Long ticketId, Long commentId, Long userId) {
        Ticket ticket = findById(ticketId);
        UserDto user = userClient.findById(userId);
        TicketComment comment = ticket.getComments().stream()
                .filter(c -> commentId.equals(c.getId()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Comentario no encontrado: " + commentId));
        boolean isModerator = user.role() == Role.ADMIN || user.role() == Role.SUPERVISOR;
        boolean isAuthor = userId.equals(comment.getAuthorId());
        if (!isModerator && !isAuthor) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No tienes permiso para eliminar este comentario");
        }
        String now = now();
        ticket.getComments().remove(comment);
        ticket.setUpdatedAt(now);
        ticket.getHistory().add(new TicketHistoryEntry(user.id(), "Comentario eliminado", now));
        return tickets.save(ticket);
    }

    private String now() {
        return LocalDateTime.now().format(DATE_FORMAT);
    }
}

// ------------------------------------------------------------
// CONTROLLER: los endpoints HTTP que consume la app Android
// ------------------------------------------------------------
@RestController
@RequestMapping("/api/tickets")
class TicketController {

    private final TicketService service;

    TicketController(TicketService service) {
        this.service = service;
    }

    // GET /api/tickets  (filtros opcionales: status, requesterId, assigneeId)
    @GetMapping
    List<Ticket> getAll(@RequestParam(required = false) TicketStatus status,
                        @RequestParam(required = false) Long requesterId,
                        @RequestParam(required = false) Long assigneeId) {
        return service.findAll(status, requesterId, assigneeId);
    }

    // GET /api/tickets/101
    @GetMapping("/{id}")
    Ticket getById(@PathVariable Long id) {
        return service.findById(id);
    }

    // POST /api/tickets
    @PostMapping
    ResponseEntity<Ticket> create(@Valid @RequestBody CreateTicketRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    // PUT /api/tickets/101
    @PutMapping("/{id}")
    Ticket update(@PathVariable Long id, @Valid @RequestBody UpdateTicketRequest request) {
        return service.update(id, request);
    }

    // PATCH /api/tickets/101/status
    @PatchMapping("/{id}/status")
    Ticket changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return service.changeStatus(id, request);
    }

    // PATCH /api/tickets/101/assign
    @PatchMapping("/{id}/assign")
    Ticket assign(@PathVariable Long id, @Valid @RequestBody AssignRequest request) {
        return service.assign(id, request);
    }

    // POST /api/tickets/101/comments
    @PostMapping("/{id}/comments")
    ResponseEntity<Ticket> addComment(@PathVariable Long id,
                                      @Valid @RequestBody CommentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addComment(id, request));
    }

    // DELETE /api/tickets/101?userId=4   (solo ADMIN)
    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id, @RequestParam Long userId) {
        service.delete(id, userId);
        return ResponseEntity.noContent().build();
    }

    // DELETE /api/tickets/101/comments/7?userId=4   (ADMIN, SUPERVISOR o el autor)
    @DeleteMapping("/{id}/comments/{commentId}")
    Ticket deleteComment(@PathVariable Long id, @PathVariable Long commentId,
                         @RequestParam Long userId) {
        return service.deleteComment(id, commentId, userId);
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
// DATOS INICIALES: los tickets de SampleData.kt (solo si la BD esta vacia)
// ------------------------------------------------------------
@Component
class DataSeeder implements CommandLineRunner {

    private final TicketRepository tickets;

    DataSeeder(TicketRepository tickets) {
        this.tickets = tickets;
    }

    @Override
    public void run(String... args) {
        if (tickets.count() == 0) {
            seedTickets();
        }
    }

    private void seedTickets() {
        Ticket t1 = ticket("Caja 3 sin conexion", "La caja 3 no abre el sistema de ventas.",
                "Soporte interno", "Infraestructura", Priority.HIGH, TicketStatus.IN_PROGRESS,
                "2026-10-12 09:15", "2026-10-12 10:40", "Tienda Centro", 1L, 2L);
        t1.getComments().add(new TicketComment(2L, "Revisando el cableado.", "2026-10-12 10:40"));
        t1.getHistory().add(new TicketHistoryEntry(1L, "Ticket creado", "2026-10-12 09:15"));
        t1.getHistory().add(new TicketHistoryEntry(3L, "Asignado a Joaquin Diaz", "2026-10-12 09:30"));
        tickets.save(t1);

        Ticket t2 = ticket("Stock distinto al real en farmacia",
                "El sistema muestra un stock distinto al que hay en bodega.",
                "Atencion en tienda", "Inventario", Priority.MEDIUM, TicketStatus.OPEN,
                "2026-10-12 11:00", "2026-10-12 11:00", "Farmacia Norte", 1L, null);
        t2.getHistory().add(new TicketHistoryEntry(1L, "Ticket creado", "2026-10-12 11:00"));
        tickets.save(t2);

        Ticket t3 = ticket("Impresora de etiquetas", "No imprime las etiquetas de precio.",
                "Soporte interno", "Hardware", Priority.LOW, TicketStatus.RESOLVED,
                "2026-10-10 15:20", "2026-10-11 09:00", "Tienda Sur", 1L, 2L);
        t3.getHistory().add(new TicketHistoryEntry(1L, "Ticket creado", "2026-10-10 15:20"));
        t3.getHistory().add(new TicketHistoryEntry(2L, "Estado: Resuelto", "2026-10-11 09:00"));
        tickets.save(t3);

        Ticket t4 = ticket("Proveedor no puede ingresar pedidos",
                "El portal de proveedores rechaza las ordenes nuevas.",
                "Proveedores", "Software", Priority.CRITICAL, TicketStatus.IN_PROGRESS,
                "2026-10-13 08:05", "2026-10-13 08:50", "Oficina central", 1L, 2L);
        t4.getComments().add(new TicketComment(2L,
                "Reproduje el error, escalando a desarrollo.", "2026-10-13 08:50"));
        t4.getHistory().add(new TicketHistoryEntry(1L, "Ticket creado", "2026-10-13 08:05"));
        t4.getHistory().add(new TicketHistoryEntry(3L, "Asignado a Joaquin Diaz", "2026-10-13 08:10"));
        tickets.save(t4);

        Ticket t5 = ticket("Lector de codigo de barras",
                "El lector de la caja 1 lee codigos de forma intermitente.",
                "Atencion en tienda", "Hardware", Priority.MEDIUM, TicketStatus.ON_HOLD,
                "2026-10-11 16:30", "2026-10-12 12:00", "Tienda Sur", 1L, 2L);
        t5.getComments().add(new TicketComment(2L,
                "Esperando repuesto del proveedor.", "2026-10-12 12:00"));
        t5.getHistory().add(new TicketHistoryEntry(1L, "Ticket creado", "2026-10-11 16:30"));
        t5.getHistory().add(new TicketHistoryEntry(2L, "Estado: En espera", "2026-10-12 12:00"));
        tickets.save(t5);

        Ticket t6 = ticket("Alerta de temperatura en refrigerador",
                "El refrigerador de la farmacia marca una temperatura fuera de rango.",
                "Fallas de infraestructura", "Infraestructura", Priority.HIGH, TicketStatus.OPEN,
                "2026-10-13 09:20", "2026-10-13 09:20", "Farmacia Norte", 1L, null);
        t6.getHistory().add(new TicketHistoryEntry(1L, "Ticket creado", "2026-10-13 09:20"));
        tickets.save(t6);
    }

    private Ticket ticket(String title, String description, String flowType, String category,
                          Priority priority, TicketStatus status, String createdAt,
                          String updatedAt, String branch, Long requesterId, Long assigneeId) {
        Ticket ticket = new Ticket();
        ticket.setTitle(title);
        ticket.setDescription(description);
        ticket.setFlowType(flowType);
        ticket.setCategory(category);
        ticket.setPriority(priority);
        ticket.setStatus(status);
        ticket.setCreatedAt(createdAt);
        ticket.setUpdatedAt(updatedAt);
        ticket.setBranch(branch);
        ticket.setRequesterId(requesterId);
        ticket.setTeam("Soporte TI");
        ticket.setAssigneeId(assigneeId);
        return ticket;
    }
}
