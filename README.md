# MPAZ Ticket

Aplicación móvil Android para centralizar los reportes de mantención (infraestructura, mobiliario y tecnología) de la escuela.
Reemplaza el aviso verbal por un ticket con número, estado y trazabilidad completa.

> Proyecto del ramo **Desarrollo de Aplicaciones Móviles (DSY1105)** – Evaluación Parcial 4.

## Integrantes

| Integrante | Responsabilidad principal |
|---|---|
| Mati *(completar apellido)* | Aplicación Android (Kotlin + Jetpack Compose), UI, Room |
| *(compañera)* | Microservicios Spring Boot, API externa, pruebas, APK firmado |

## Funcionalidades (app móvil)

- **Registro e inicio de sesión** con formularios validados (correo, contraseña con letras y números, confirmación).
- **Tres roles**: Funcionario, Encargado de TI y Personal auxiliar. **Todos ven todos los tickets** (pestañas *Todos / Míos / Asignados a mí*), pero cada rol solo puede actuar según sus permisos; quien no participa en un ticket lo ve en solo lectura:
  - *Funcionario*: crea tickets (título, categoría, ubicación, descripción y documentos opcionales), edita o elimina los suyos mientras estén *Pendiente* y cierra los *Solucionado*.
  - *Encargado de TI*: define prioridad, asigna el ticket a personal auxiliar o a un encargado de TI (incluido él mismo), cambia el estado y comenta.
  - *Personal auxiliar*: pasa los tickets que tiene asignados a *En proceso* o *Solucionado*.
- **Recuperación de contraseña** en dos pasos (código de 6 dígitos con vigencia de 10 minutos; el correo se simula en pantalla porque no hay servidor de correo).
- **Perfil de usuario**: datos de la cuenta, resumen de tickets creados/asignados/resueltos, edición del nombre y cambio de contraseña.
- **Recursos nativos**: (1) **cámara**, con solicitud del permiso `CAMERA` en tiempo de ejecución y foto guardada en el almacenamiento privado; (2) **selector de documentos** del sistema (almacenamiento) para adjuntar archivos de cualquier tipo.
- **Documentos adjuntos**: hasta 10 por ticket y 10 MB cada uno, con miniatura redondeada de las imágenes y apertura con otras aplicaciones (vía `FileProvider`).
- **Animaciones**: transiciones entre pantallas, errores y pasos de recuperación animados, cambio de color en las etiquetas de estado y reordenamiento animado de la lista.
- **Estados**: Pendiente → Revisado → Asignado → En proceso → Solucionado → Cerrado.
- **Número de ticket** (`MPZ-0001`), filtro por estado, detalle con foto.
- **Historial y comentarios**: cada cambio de estado, prioridad o asignación queda registrado con autor y fecha.
- **Almacenamiento local con Room (SQLite)** para seguir trabajando sin conexión.

## Arquitectura

MVVM por paquetes (`cl.mpaz.ticket`):

```
model/        Entidades y enums (Usuario, Ticket, Comentario, Rol, EstadoTicket...)
data/local/   Room: AppDatabase y DAOs
data/repository/  Interfaces + implementaciones locales (el microservicio se enchufa aquí)
session/      Sesión activa
util/         Validadores, reglas por rol, formato
ui/           Pantallas Compose + ViewModels (auth, tickets, perfil), componentes, navegación, tema
```

**Manejo de errores:** `util/Errores.kt` define una jerarquía de excepciones propias (`MpazException` y sus subclases). Los repositorios las lanzan y los ViewModels las capturan de forma específica para mostrar un mensaje claro al usuario.

Los repositorios son interfaces (`UsuarioRepository`, `TicketRepository`): la implementación remota con Retrofit se agrega
en `AppContainer.kt` sin modificar pantallas ni ViewModels.

## Endpoints utilizados

*(completar al integrar los microservicios y la API externa)*

| Origen | Método | Endpoint | Uso |
|---|---|---|---|
| Microservicio de usuarios | | | |
| Microservicio de tickets | GET | `/api/tickets` | Listar tickets |
| Microservicio de tickets | GET | `/api/tickets/{id}` | Obtener un ticket |
| Microservicio de tickets | POST | `/api/tickets` | Crear ticket |
| Microservicio de tickets | PUT | `/api/tickets/{id}` | Actualizar ticket |
| Microservicio de tickets | DELETE | `/api/tickets/{id}` | Eliminar ticket |
| Microservicio de tickets | GET | `/api/health` | Health check (monitor de uptime; consulta la BD) |
| API externa (Open-Meteo) | GET | `https://api.open-meteo.com/v1/forecast` | Clima actual de Santiago en la lista de tickets |

## Pasos para ejecutar

1. Abrir la carpeta del proyecto en **Android Studio** y esperar el *Sync* de Gradle.
2. Ejecutar en un emulador o dispositivo con **Android 13 (API 33) o superior**.
3. **Microservicio** (`microservicio-tickets`): ejecutar `./mvnw spring-boot:run` (puerto 8080). Comprobar con `http://localhost:8080/api/health`.
4. **URL del microservicio en la app**: por defecto es `http://10.0.2.2:8080/` (emulador). Para un celular físico, usar la IP del PC en la misma red Wi-Fi, ya sea en `gradle.properties` (`mpaz.url=http://IP_DEL_PC:8080/`) o al compilar con `-Pmpaz.url=...`.
5. Cuentas de prueba (clave `Mpaz1234`): `ti@mpaz.cl` (Encargado TI), `auxiliar@mpaz.cl` y `auxiliar2@mpaz.cl` (Auxiliares), `funcionario@mpaz.cl` (Funcionario).
   También se puede crear una cuenta nueva desde *Regístrate*.

## APK firmado y .jks

*(agregar captura del APK firmado y del archivo .jks)*
