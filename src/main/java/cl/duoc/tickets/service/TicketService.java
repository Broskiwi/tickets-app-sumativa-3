package cl.duoc.tickets.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.ObjectMapper;

import cl.duoc.tickets.model.Ticket;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;

@Service
public class TicketService {

    private final Map<String, Ticket> tickets = new ConcurrentHashMap<>();
    private final S3Client s3;
    private final ObjectMapper mapper;
    private final String bucket;
    private final ColaService colaService;

    public TicketService(S3Client s3, ObjectMapper mapper, @Value("${aws.s3.bucket}") String bucket,
                         ColaService colaService) {
        this.s3 = s3;
        this.mapper = mapper;
        this.bucket = bucket;
        this.colaService = colaService;
    }

    // 1. Generar ticket
    public Ticket generar(Ticket datos) {
        validar(datos);
        Ticket t = new Ticket();
        t.setId(UUID.randomUUID().toString());
        t.setEvento(datos.getEvento());
        t.setUsuario(datos.getUsuario());
        t.setTipo(datos.getTipo().toUpperCase());
        t.setCantidad(datos.getCantidad());
        t.setPrecio(datos.getPrecio());
        t.setFecha(LocalDateTime.now());
        tickets.put(t.getId(), t);
        colaService.enviar("GENERAR", t);
        return t;
    }

    // 2. Subir ticket a S3
    public Ticket subirS3(String id) {
        Ticket t = buscar(id);
        String key = "tickets/" + t.getEvento() + "/" + t.getUsuario() + "/" + t.getId() + ".json";
        t.setS3Key(key);
        try {
            s3.putObject(PutObjectRequest.builder().bucket(bucket).key(key).contentType("application/json").build(),
                    RequestBody.fromBytes(mapper.writeValueAsBytes(t)));
        } catch (Exception e) {
            t.setS3Key(null);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error al subir a S3: " + e.getMessage());
        }
        return t;
    }

    // 3. Descargar tickets desde S3 por usuario o evento
    public List<Ticket> descargar(String usuario, String evento) {
        if (usuario == null && evento == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debe indicar usuario o evento");
        }
        String prefijo = evento != null ? "tickets/" + evento + "/" : "tickets/";
        List<Ticket> resultado = new ArrayList<>();
        try {
            List<S3Object> objetos = s3.listObjectsV2Paginator(
                    ListObjectsV2Request.builder().bucket(bucket).prefix(prefijo).build()).contents().stream().toList();
            for (S3Object o : objetos) {
                // key = tickets/{evento}/{usuario}/{id}.json
                String[] partes = o.key().split("/");
                if (partes.length < 4) continue;
                if (usuario != null && !partes[2].equals(usuario)) continue;
                byte[] contenido = s3.getObjectAsBytes(
                        GetObjectRequest.builder().bucket(bucket).key(o.key()).build()).asByteArray();
                resultado.add(mapper.readValue(contenido, Ticket.class));
            }
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error al leer S3: " + e.getMessage());
        }
        return resultado;
    }

    // 4. Modificar detalles del ticket
    public Ticket modificar(String id, Ticket datos) {
        Ticket t = buscar(id);
        if (datos.getEvento() != null) t.setEvento(datos.getEvento());
        if (datos.getUsuario() != null) t.setUsuario(datos.getUsuario());
        if (datos.getTipo() != null) t.setTipo(datos.getTipo().toUpperCase());
        if (datos.getCantidad() != null) t.setCantidad(datos.getCantidad());
        if (datos.getPrecio() != null) t.setPrecio(datos.getPrecio());
        validar(t);
        // si ya estaba en S3, se reemplaza el archivo con los nuevos datos
        if (t.getS3Key() != null) {
            borrarDeS3(t.getS3Key());
            subirS3(id);
        }
        colaService.enviar("MODIFICAR", t);
        return t;
    }

    // 5. Eliminar ticket especifico
    public void eliminar(String id) {
        Ticket t = buscar(id);
        if (t.getS3Key() != null) {
            borrarDeS3(t.getS3Key());
        }
        tickets.remove(id);
        colaService.enviar("ELIMINAR", t);
    }

    // 6. Estadisticas de ventas y reservas por evento
    public Map<String, Map<String, Object>> estadisticas() {
        Map<String, Map<String, Object>> stats = new LinkedHashMap<>();
        for (Ticket t : tickets.values()) {
            Map<String, Object> e = stats.computeIfAbsent(t.getEvento(), k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("ventas", 0);
                m.put("reservas", 0);
                m.put("entradasVendidas", 0);
                m.put("entradasReservadas", 0);
                m.put("montoVentas", 0.0);
                return m;
            });
            if ("VENTA".equals(t.getTipo())) {
                e.put("ventas", (int) e.get("ventas") + 1);
                e.put("entradasVendidas", (int) e.get("entradasVendidas") + t.getCantidad());
                e.put("montoVentas", (double) e.get("montoVentas") + t.getCantidad() * t.getPrecio());
            } else {
                e.put("reservas", (int) e.get("reservas") + 1);
                e.put("entradasReservadas", (int) e.get("entradasReservadas") + t.getCantidad());
            }
        }
        return stats;
    }

    private Ticket buscar(String id) {
        Ticket t = tickets.get(id);
        if (t == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket no encontrado: " + id);
        }
        return t;
    }

    private void borrarDeS3(String key) {
        s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }

    private void validar(Ticket t) {
        if (t.getEvento() == null || t.getUsuario() == null || t.getTipo() == null
                || t.getCantidad() == null || t.getPrecio() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Campos obligatorios: evento, usuario, tipo, cantidad, precio");
        }
        String tipo = t.getTipo().toUpperCase();
        if (!tipo.equals("VENTA") && !tipo.equals("RESERVA")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tipo debe ser VENTA o RESERVA");
        }
    }
}
