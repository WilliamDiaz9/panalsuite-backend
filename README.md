# PanalSuite - Backend (microservicios Spring Boot)

| Servicio | Puerto | Base de datos | Responsabilidad |
|---|---|---|---|
| users-service | 8081 | H2 archivo `./data/users` | Usuarios, roles y login |
| tickets-service | 8082 | H2 archivo `./data/tickets` | Tickets, comentarios e historial |

`tickets-service` consulta a `users-service` por HTTP (`UserClient`) para validar usuarios y roles.

## Como ejecutar
1. Abrir `users-service` y ejecutar `UsersServiceApplication` (o `mvn spring-boot:run`).
2. Abrir `tickets-service` y ejecutar `TicketsServiceApplication` (o `mvn spring-boot:run`).
Siempre en ese orden: el servicio de tickets necesita que el de usuarios este arriba.

## Endpoints users-service (8081)
- POST /api/auth/login
- GET /api/users, GET /api/users?role=RESOLVER, GET /api/users/{id}

## Endpoints tickets-service (8082)
- GET /api/tickets (filtros: status, requesterId, assigneeId), GET /api/tickets/{id}
- POST /api/tickets, PUT /api/tickets/{id}
- PATCH /api/tickets/{id}/status, PATCH /api/tickets/{id}/assign
- POST /api/tickets/{id}/comments
- DELETE /api/tickets/{id}?userId= (solo ADMIN)
- DELETE /api/tickets/{id}/comments/{commentId}?userId= (ADMIN, SUPERVISOR o el autor)

## Base de datos en la nube (Neon, opcional)
Por defecto cada servicio usa H2 local. Para usar PostgreSQL en Neon (compartido):
1. Crear en Neon dos bases: `users` y `tickets`.
2. En cada servicio, copiar `run-neon.example.ps1` a `run-neon.ps1` y poner host, usuario y clave.
3. Ejecutar `.\run-neon.ps1` desde la carpeta del servicio.
`run-neon.ps1` esta en .gitignore: las credenciales no se suben a GitHub.
