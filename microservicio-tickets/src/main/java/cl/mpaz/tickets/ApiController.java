package cl.mpaz.tickets;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class ApiController {

    public record Login(String correo, String password) {}
    public record Registro(UUID id, String nombre, String correo, String passwordHash, String rol) {}
    public record Ticket(UUID id, String titulo, String categoria, String ubicacion, String descripcion,
                         String prioridad, String estado, UUID solicitanteId, UUID asignadoId, UUID duplicadoDe,
                         long creadoEn, long actualizadoEn, Long resueltoEn, Long eliminadoEn) {}
    public record Comentario(UUID id, UUID ticketId, String texto, boolean esCambioAutomatico, long creadoEn) {}
    public record Cambios(List<Ticket> tickets, List<Comentario> comentarios) {}

    private final JdbcTemplate db;
    private final Token token;

    public ApiController(JdbcTemplate db, Token token) {
        this.db = db;
        this.token = token;
    }

    private static final Map<String, List<String>> ESQUEMA = new LinkedHashMap<>();
    static {
        ESQUEMA.put("usuarios", List.of("id", "nombre", "correo", "password_hash", "rol"));
        ESQUEMA.put("tickets", List.of("id", "numero", "titulo", "categoria", "ubicacion", "descripcion", "prioridad",
                "estado", "solicitante_id", "asignado_id", "duplicado_de", "creado_en", "actualizado_en",
                "resuelto_en", "eliminado_en"));
        ESQUEMA.put("comentarios", List.of("id", "ticket_id", "autor_id", "texto", "es_cambio_automatico", "creado_en"));
        ESQUEMA.put("adjuntos", List.of("id", "ticket_id", "subido_por_id", "nombre", "tipo_mime", "tamano",
                "contenido", "creado_en", "eliminado_en"));
    }

    /** Diagnóstico para UptimeBot y para depurar: conexión, tablas/columnas y un INSERT de prueba (se revierte). */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> r = new LinkedHashMap<>();
        try {
            db.queryForObject("SELECT 1", Integer.class);
        } catch (Exception e) {
            r.put("status", "DOWN");
            r.put("db", "ERROR de conexion: " + causaRaiz(e));
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(r);
        }
        r.put("db", "UP");

        List<String> problemas = new ArrayList<>();
        for (var tabla : ESQUEMA.entrySet()) {
            Map<String, String> tipos = new HashMap<>();
            for (var fila : db.queryForList("SELECT column_name, data_type FROM information_schema.columns "
                    + "WHERE table_schema = current_schema() AND table_name = ?", tabla.getKey())) {
                tipos.put((String) fila.get("column_name"), (String) fila.get("data_type"));
            }
            if (tipos.isEmpty()) {
                problemas.add("falta la tabla " + tabla.getKey());
                continue;
            }
            for (String c : tabla.getValue()) {
                String tipo = tipos.get(c);
                if (tipo == null) {
                    problemas.add("falta la columna " + tabla.getKey() + "." + c);
                    continue;
                }
                String debe = (c.equals("id") || c.endsWith("_id") || c.equals("duplicado_de")) ? "uuid"
                        : c.endsWith("_en") ? "bigint" : null;
                if (debe != null && !debe.equals(tipo)) {
                    problemas.add(tabla.getKey() + "." + c + " es " + tipo + " y debe ser " + debe);
                }
            }
        }
        r.put("esquema", problemas.isEmpty() ? "OK" : problemas);

        if (problemas.isEmpty()) {
            try {
                db.execute((ConnectionCallback<Void>) con -> {
                    boolean auto = con.getAutoCommit();
                    con.setAutoCommit(false);
                    try {
                        UUID u = UUID.randomUUID();
                        try (var ps = con.prepareStatement("INSERT INTO usuarios (id, nombre, correo, password_hash, rol) VALUES (?, ?, ?, ?, ?)")) {
                            ps.setObject(1, u);
                            ps.setString(2, "diag");
                            ps.setString(3, "diag-" + u + "@test");
                            ps.setString(4, "x");
                            ps.setString(5, "CLIENTE");
                            ps.executeUpdate();
                        }
                        try (var ps = con.prepareStatement("INSERT INTO tickets (id, titulo, categoria, ubicacion, descripcion, solicitante_id, creado_en, actualizado_en, eliminado_en) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                            ps.setObject(1, UUID.randomUUID());
                            ps.setString(2, "diag");
                            ps.setString(3, "TECNOLOGIA");
                            ps.setString(4, "diag");
                            ps.setString(5, "diag");
                            ps.setObject(6, u);
                            ps.setLong(7, 1L);
                            ps.setLong(8, 1L);
                            ps.setNull(9, java.sql.Types.BIGINT);
                            ps.executeUpdate();
                        }
                        return null;
                    } finally {
                        con.rollback(); // no deja nada guardado
                        con.setAutoCommit(auto);
                    }
                });
                r.put("insertPrueba", "OK (revertido)");
                r.put("usuarios", db.queryForObject("SELECT count(*) FROM usuarios", Integer.class));
            } catch (Exception e) {
                r.put("insertPrueba", "ERROR: " + causaRaiz(e));
                problemas.add("el INSERT de prueba fallo");
            }
        }
        r.put("status", problemas.isEmpty() ? "UP" : "PROBLEMA");
        return ResponseEntity.status(problemas.isEmpty() ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE).body(r);
    }

    private static String causaRaiz(Throwable e) {
        while (e.getCause() != null && e.getCause() != e) e = e.getCause();
        String m = String.valueOf(e.getMessage()).split("\n")[0];
        return e.getClass().getSimpleName() + ": " + (m.length() > 300 ? m.substring(0, 300) : m);
    }

    @PostMapping("/auth/login")
    public Map<String, Object> login(@RequestBody Login l) throws Exception {
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(l.password().getBytes(StandardCharsets.UTF_8)));
        var filas = db.queryForList(
                "SELECT id, nombre, correo, rol FROM usuarios WHERE correo = ? AND password_hash = ?",
                l.correo().trim().toLowerCase(), hash);
        if (filas.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales incorrectas");
        return sesion(filas.get(0));
    }

    // Recibe el hash para poder subir cuentas creadas sin conexión
    @PostMapping("/auth/registro")
    public Map<String, Object> registro(@RequestBody Registro r) {
        if (!"CLIENTE".equals(r.rol()) && !"FUNCIONARIO".equals(r.rol()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rol no permitido");
        String correo = r.correo().trim().toLowerCase();
        try {
            db.update("INSERT INTO usuarios (id, nombre, correo, password_hash, rol) VALUES (?, ?, ?, ?, ?)",
                    r.id(), r.nombre().trim(), correo, r.passwordHash(), r.rol());
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se pudo crear la cuenta (¿correo repetido?)");
        }
        return sesion(Map.of("id", r.id(), "nombre", r.nombre(), "correo", correo, "rol", r.rol()));
    }

    /** Descarga todo lo que el usuario puede ver. */
    @GetMapping("/sync")
    public Map<String, Object> bajar(@RequestHeader("Authorization") String auth) {
        UUID yo = token.validar(auth);
        String rol = rol(yo);
        // El filtro sale de un valor fijo según el rol; el id siempre va como parámetro
        String filtro = switch (rol) {
            case "ENCARGADO_TI" -> "(TRUE OR CAST(? AS uuid) IS NULL)";
            case "AUXILIAR" -> "t.asignado_id = ?";
            default -> "t.solicitante_id = ?";
        };
        var tickets = db.queryForList("""
                SELECT t.id, t.numero, t.titulo, t.categoria, t.ubicacion, t.descripcion, t.prioridad, t.estado,
                  t.solicitante_id AS "solicitanteId", s.nombre AS "solicitanteNombre",
                  t.asignado_id AS "asignadoId", a.nombre AS "asignadoNombre", t.duplicado_de AS "duplicadoDe",
                  t.creado_en AS "creadoEn", t.actualizado_en AS "actualizadoEn",
                  t.resuelto_en AS "resueltoEn", t.eliminado_en AS "eliminadoEn"
                FROM tickets t JOIN usuarios s ON s.id = t.solicitante_id
                LEFT JOIN usuarios a ON a.id = t.asignado_id
                WHERE\s""" + filtro, yo);
        var comentarios = db.queryForList("""
                SELECT c.id, c.ticket_id AS "ticketId", c.autor_id AS "autorId", u.nombre AS "autorNombre",
                  c.texto, c.es_cambio_automatico AS "esCambioAutomatico", c.creado_en AS "creadoEn"
                FROM comentarios c JOIN tickets t ON t.id = c.ticket_id JOIN usuarios u ON u.id = c.autor_id
                WHERE\s""" + filtro, yo);
        var asignables = db.queryForList(
                "SELECT id, nombre, correo, rol FROM usuarios WHERE rol IN ('ENCARGADO_TI', 'AUXILIAR')");
        var adjuntos = db.queryForList("""
                SELECT d.id, d.ticket_id AS "ticketId", d.subido_por_id AS "autorId", u.nombre AS "autorNombre",
                  d.nombre, d.tipo_mime AS "tipoMime", d.creado_en AS "creadoEn", d.eliminado_en AS "eliminadoEn"
                FROM adjuntos d JOIN tickets t ON t.id = d.ticket_id JOIN usuarios u ON u.id = d.subido_por_id
                WHERE\s""" + filtro, yo);
        return Map.of("tickets", tickets, "comentarios", comentarios, "asignables", asignables,
                "adjuntos", adjuntos);
    }

    /** Sube lo guardado en el teléfono. Devuelve los ids que no se aceptaron. */
    @PostMapping("/sync")
    public Map<String, Object> subir(@RequestHeader("Authorization") String auth, @RequestBody Cambios cambios) {
        UUID yo = token.validar(auth);
        String rol = rol(yo);
        List<UUID> rechazados = new ArrayList<>();
        for (Ticket t : cambios.tickets()) {
            try {
                if (!guardar(t, yo, rol)) rechazados.add(t.id());
            } catch (DataIntegrityViolationException e) {
                rechazados.add(t.id());
            }
        }
        for (Comentario c : cambios.comentarios()) {
            Integer participa = db.queryForObject("""
                    SELECT count(*) FROM tickets WHERE id = ?
                      AND (? = 'ENCARGADO_TI' OR solicitante_id = ? OR asignado_id = ?)""",
                    Integer.class, c.ticketId(), rol, yo, yo);
            if (participa == null || participa == 0) {
                rechazados.add(c.id());
                continue;
            }
            db.update("""
                    INSERT INTO comentarios (id, ticket_id, autor_id, texto, es_cambio_automatico, creado_en)
                    VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (id) DO NOTHING""",
                    c.id(), c.ticketId(), yo, c.texto(), c.esCambioAutomatico(), c.creadoEn());
        }
        return Map.of("rechazados", rechazados);
    }

    @PutMapping("/adjuntos/{id}")
    public void subirAdjunto(@RequestHeader("Authorization") String auth, @PathVariable UUID id,
                             @RequestParam UUID ticketId, @RequestParam String nombre,
                             @RequestParam String tipoMime, @RequestParam long creadoEn,
                             @RequestBody byte[] contenido) {
        UUID yo = token.validar(auth);
        exigirAcceso(ticketId, yo);
        db.update("""
                INSERT INTO adjuntos (id, ticket_id, subido_por_id, nombre, tipo_mime, tamano, contenido, creado_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (id) DO NOTHING""",
                id, ticketId, yo, nombre, tipoMime, contenido.length, contenido, creadoEn);
    }

    @GetMapping("/adjuntos/{id}")
    public byte[] bajarAdjunto(@RequestHeader("Authorization") String auth, @PathVariable UUID id) {
        UUID yo = token.validar(auth);
        var filas = db.queryForList("SELECT ticket_id FROM adjuntos WHERE id = ?", UUID.class, id);
        if (filas.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        exigirAcceso(filas.get(0), yo);
        return db.queryForObject("SELECT contenido FROM adjuntos WHERE id = ?", byte[].class, id);
    }

    @DeleteMapping("/adjuntos/{id}")
    public void borrarAdjunto(@RequestHeader("Authorization") String auth, @PathVariable UUID id) {
        UUID yo = token.validar(auth);
        db.update("UPDATE adjuntos SET eliminado_en = ?, contenido = NULL WHERE id = ? AND (subido_por_id = ? OR ? = 'ENCARGADO_TI')",
                System.currentTimeMillis(), id, yo, rol(yo));
    }

    private void exigirAcceso(UUID ticketId, UUID yo) {
        Integer n = db.queryForObject(
                "SELECT count(*) FROM tickets WHERE id = ? AND (? = 'ENCARGADO_TI' OR solicitante_id = ? OR asignado_id = ?)",
                Integer.class, ticketId, rol(yo), yo, yo);
        if (n == null || n == 0) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    // Aplica los permisos por rol. Gana el cambio más reciente (actualizado_en).
    private boolean guardar(Ticket t, UUID yo, String rol) {
        boolean ti = rol.equals("ENCARGADO_TI");
        var filas = db.queryForList("SELECT estado FROM tickets WHERE id = ?", t.id());
        if (filas.isEmpty()) {
            if (rol.equals("AUXILIAR")) return false;
            db.update("""
                    INSERT INTO tickets (id, titulo, categoria, ubicacion, descripcion, solicitante_id,
                      creado_en, actualizado_en, eliminado_en) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                    t.id(), t.titulo(), t.categoria(), t.ubicacion(), t.descripcion(), yo,
                    t.creadoEn(), t.actualizadoEn(), t.eliminadoEn());
            // TI puede haber priorizado o asignado antes de reconectarse
            return !ti || guardar(t, yo, rol);
        }
        String actual = (String) filas.get(0).get("estado");
        if (ti) {
            db.update("""
                    UPDATE tickets SET titulo = ?, categoria = ?, ubicacion = ?, descripcion = ?, prioridad = ?,
                      estado = ?, asignado_id = ?, duplicado_de = ?, actualizado_en = ?, resuelto_en = ?,
                      eliminado_en = ? WHERE id = ? AND actualizado_en <= ?""",
                    t.titulo(), t.categoria(), t.ubicacion(), t.descripcion(), t.prioridad(), t.estado(),
                    t.asignadoId(), t.duplicadoDe(), t.actualizadoEn(), t.resueltoEn(), t.eliminadoEn(),
                    t.id(), t.actualizadoEn());
            return true;
        }
        if (rol.equals("AUXILIAR")) {
            if (!List.of("EN_PROCESO", "SOLUCIONADO").contains(t.estado())) return false;
            return db.update("""
                    UPDATE tickets SET estado = ?, resuelto_en = ?, actualizado_en = ?
                    WHERE id = ? AND asignado_id = ? AND estado NOT IN ('CERRADO', 'RECHAZADO')
                      AND actualizado_en <= ?""",
                    t.estado(), t.resueltoEn(), t.actualizadoEn(), t.id(), yo, t.actualizadoEn()) == 1;
        }
        if (actual.equals("SOLUCIONADO") && "CERRADO".equals(t.estado())) {
            return db.update("""
                    UPDATE tickets SET estado = 'CERRADO', actualizado_en = ?
                    WHERE id = ? AND solicitante_id = ?""", t.actualizadoEn(), t.id(), yo) == 1;
        }
        return db.update("""
                UPDATE tickets SET titulo = ?, categoria = ?, ubicacion = ?, descripcion = ?,
                  eliminado_en = ?, actualizado_en = ?
                WHERE id = ? AND solicitante_id = ? AND estado = 'PENDIENTE' AND actualizado_en <= ?""",
                t.titulo(), t.categoria(), t.ubicacion(), t.descripcion(), t.eliminadoEn(), t.actualizadoEn(),
                t.id(), yo, t.actualizadoEn()) == 1;
    }

    private String rol(UUID id) {
        var filas = db.queryForList("SELECT rol FROM usuarios WHERE id = ?", String.class, id);
        if (filas.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario inexistente");
        return filas.get(0);
    }

    private Map<String, Object> sesion(Map<String, Object> usuario) {
        return Map.of("token", token.crear((UUID) usuario.get("id")), "usuario", usuario);
    }
}
