package cl.duoc.tickets.controller;

import cl.duoc.tickets.model.Ticket;
import cl.duoc.tickets.service.ColaService;
import cl.duoc.tickets.service.TicketService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/tickets")
public class TicketController {

    private final TicketService service;
    private final ColaService colaService;

    public TicketController(TicketService service, ColaService colaService) {
        this.service = service;
        this.colaService = colaService;
    }

    // Generar tickets
    @PostMapping
    public ResponseEntity<Ticket> generar(@RequestBody Ticket ticket) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.generar(ticket));
    }

    // Subir tickets a S3
    @PostMapping("/{id}/s3")
    public Ticket subirS3(@PathVariable String id) {
        return service.subirS3(id);
    }

    // Descargar tickets por usuario o evento
    @GetMapping("/descargar")
    public List<Ticket> descargar(@RequestParam(required = false) String usuario,
                                  @RequestParam(required = false) String evento) {
        return service.descargar(usuario, evento);
    }

    // Modificar detalles del ticket
    @PutMapping("/{id}")
    public Ticket modificar(@PathVariable String id, @RequestBody Ticket ticket) {
        return service.modificar(id, ticket);
    }

    // Eliminar tickets especificos
    @DeleteMapping("/{id}")
    public Map<String, String> eliminar(@PathVariable String id) {
        service.eliminar(id);
        return Map.of("mensaje", "Ticket " + id + " eliminado");
    }

    // Reportar estadisticas de ventas y reservas por evento
    @GetMapping("/estadisticas")
    public Map<String, Map<String, Object>> estadisticas() {
        return service.estadisticas();
    }

    // Consumir los mensajes de la cola 1 y guardarlos en Oracle Cloud
    @PostMapping("/consumir")
    public Map<String, Object> consumir() {
        return colaService.consumirCola1();
    }
}
