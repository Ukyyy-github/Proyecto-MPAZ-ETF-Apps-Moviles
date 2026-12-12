package cl.mpaz.tickets;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Token firmado (HMAC): "idUsuario.expira.firma". No se puede falsificar sin el secreto. */
@Component
public class Token {
    private final byte[] secreto;

    public Token(@Value("${mpaz.secreto}") String secreto) {
        this.secreto = secreto.getBytes(StandardCharsets.UTF_8);
    }

    public String crear(UUID id) {
        String datos = id + "." + (System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000);
        return datos + "." + firmar(datos);
    }

    public UUID validar(String cabecera) {
        try {
            String[] p = cabecera.replace("Bearer ", "").split("\\.");
            boolean firmaOk = MessageDigest.isEqual(firmar(p[0] + "." + p[1]).getBytes(), p[2].getBytes());
            if (firmaOk && Long.parseLong(p[1]) > System.currentTimeMillis()) return UUID.fromString(p[0]);
        } catch (RuntimeException e) {
            // token mal formado: cae al 401
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sesión no válida");
    }

    private String firmar(String datos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(datos.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
