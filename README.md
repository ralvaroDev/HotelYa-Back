# HotelYa Backend

Backend del catálogo y del panel de dueños, desarrollado con Spring Boot, Java 25, Gradle y PostgreSQL.

## Ejecución local

Requisitos: Java 25, Docker en ejecución, Supabase CLI y Python 3.

Ejecutar desde `HotelYa-Back`:

```bash
./scripts/run-local.sh
```

Inicia Supabase local y el backend.

```bash
./scripts/stop-local.sh
```

Detiene el backend y Supabase local, conservando los datos.

## Seed local

Una vez iniciado el backend local, ejecutar:

```bash
./scripts/seed-local.sh
```

Carga el catálogo de ejemplo; no crea cuentas.

## Validación y errores

Los DTO de entrada usan Jakarta Bean Validation y `@Valid`, incluida la validación de listas anidadas. El registro exige al menos ocho caracteres y como máximo 72 bytes UTF-8; el login valida las credenciales sin aplicar el mínimo del registro.

`@RestControllerAdvice` devuelve `{ message, fields }`, con rutas de controles como `rates.0.amount` o `stayCards.0.title`. Los errores no previstos devuelven HTTP 500 con un mensaje genérico; los detalles técnicos quedan en el registro del servidor. Las reglas que dependen de propiedad, publicación o datos persistidos permanecen en servicios.

## Pruebas

```bash
./gradlew test    # Ejecuta las pruebas unitarias y genera el reporte de cobertura.
./gradlew check   # Ejecuta las pruebas unitarias y verifica los mínimos de cobertura.
./gradlew build   # Compila, empaqueta y ejecuta las verificaciones.
```

Con PostgreSQL local activo, ejecutar `./scripts/test-integration.sh` para los contratos HTTP, JWT, validaciones y persistencia en el esquema aislado `hotelya_test`. No ejecutarlo simultáneamente con las pruebas de navegador del dueño. Los datos de uso normal pertenecen a `hotelya`.

## Capas de persistencia

- `controller`: atiende las peticiones HTTP y delega en los servicios.
- `service`: aplica las reglas de negocio y coordina la autorización y las transacciones.
- `repository`: accede a PostgreSQL mediante Spring Data JPA/Hibernate.
- `model`: define las entidades y sus mapeos Jakarta Persistence.

Flyway gestiona las migraciones del esquema; Hibernate valida el mapeo de las entidades.

## Administración global

El login administrativo usa `/api/admin/auth/{csrf,login,refresh,logout,me}` y tablas `admin_account`/`admin_session` independientes. No existe registro público ni creación automática de administradores. Las cuentas se insertan explícitamente con correo normalizado y contraseña BCrypt.

`GET /api/admin/hotels` y `GET /api/admin/hotels/{id}` requieren una sesión administrativa y consultan solo hoteles publicados. Las sesiones de dueños y administradores no son intercambiables. La migración Flyway crea las tablas sin insertar credenciales.
