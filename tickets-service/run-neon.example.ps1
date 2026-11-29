# 1) Copia este archivo como run-neon.ps1 (ese nombre esta en .gitignore y NO se sube a GitHub)
# 2) Reemplaza los valores con los de tu consola de Neon
# 3) Ejecuta desde la carpeta de este servicio:  .\run-neon.ps1

$env:NEON_DB_URL = "jdbc:postgresql://HOST_DE_NEON/tickets?sslmode=require"
$env:NEON_DB_USER = "USUARIO_DE_NEON"
$env:NEON_DB_PASSWORD = "CLAVE_DE_NEON"

mvn spring-boot:run "-Dspring-boot.run.profiles=neon"
