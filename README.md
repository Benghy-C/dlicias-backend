# D'licias Fast Food · Backend

API REST del sistema de pedidos y ventas de D'licias Fast Food, un restaurante de pollo broaster y hamburguesas. Reemplaza los pedidos en papel y por teléfono con un flujo digital que va del cliente a la cocina, la caja y el reparto.

![Vistas del sistema: pedido del cliente, chatbot, cocina, caja, reparto y panel del dueño](docs/preview.jpg)

Frontend: [dlicias-frontend](https://github.com/Benghy-C/dlicias-frontend)

## Tecnologías

| Área | Herramientas |
| --- | --- |
| Lenguaje y framework | Java 17, Spring Boot 4 |
| Datos | PostgreSQL, Spring Data JPA, Flyway (migraciones versionadas) |
| Seguridad | Spring Security, JWT, verificación por código OTP enviado por correo |
| Tiempo real | WebSocket para el seguimiento de pedidos |
| Integraciones | Niubiz (pagos con tarjeta), Nubefact (boletas y facturas electrónicas), Resend (correo), Supabase Storage (imágenes), consulta de DNI y RUC, Groq (chatbot) |
| Infraestructura | Docker, Maven |

## Funcionalidades

- **Clientes:** registro, inicio de sesión, recuperación de contraseña con OTP y direcciones de entrega con cobertura.
- **Pedidos:** creación desde la web o el salón, estados en tiempo real para cocina, caja y reparto.
- **Caja:** apertura y cierre por turnos, pagos en efectivo, Yape o tarjeta, y emisión de comprobantes electrónicos.
- **Administración:** productos, categorías, imágenes, empleados, roles y horarios de atención.
- **Chatbot:** responde dudas de los clientes sobre la carta y sus pedidos.

## Ejecución local

Requisitos: Java 17 o superior, Maven (incluido con `mvnw`) y PostgreSQL.

```bash
./mvnw spring-boot:run
```

La API se inicia en `http://localhost:8080`. La conexión y las integraciones se configuran con variables de entorno, por ejemplo:

| Variable | Uso |
| --- | --- |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | Base de datos PostgreSQL |
| `JWT_SECRET` | Firma de los tokens de sesión |
| `SPRING_MAIL_PASSWORD`, `MAIL_FROM` | Envío de correos y códigos OTP |
| `NIUBIZ_*`, `NUBEFACT_*`, `SUPABASE_*`, `GROQ_API_KEY` | Integraciones externas (opcionales en desarrollo) |

Sin las variables de Niubiz, los pagos usan el entorno de pruebas (sandbox).

## Autor

Benghy Castilla · Desarrollador Full Stack
