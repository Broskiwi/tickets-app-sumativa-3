package cl.duoc.tickets.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;

import cl.duoc.tickets.config.RabbitMQConfig;
import cl.duoc.tickets.model.MensajeTicket;
import cl.duoc.tickets.model.Ticket;
import cl.duoc.tickets.model.TicketCola;
import cl.duoc.tickets.repository.TicketColaRepository;

@Service
public class ColaService {

    private static final Logger log = LoggerFactory.getLogger(ColaService.class);

    private final RabbitTemplate rabbitTemplate;
    private final TicketColaRepository repositorio;
    private final ObjectMapper mapper;

    public ColaService(RabbitTemplate rabbitTemplate, TicketColaRepository repositorio, ObjectMapper mapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.repositorio = repositorio;
        this.mapper = mapper;
    }

    public void enviar(String operacion, Ticket ticket) {
        String mensaje;
        try {
            mensaje = mapper.writeValueAsString(new MensajeTicket(operacion, ticket));
        } catch (Exception e) {
            log.error("No se pudo serializar el ticket {}", ticket.getId(), e);
            return;
        }

        try {
            rabbitTemplate.convertAndSend(RabbitMQConfig.COLA_1, mensaje);
            log.info("Ticket {} enviado a la cola 1 con la operacion {}", ticket.getId(), operacion);
        } catch (Exception e) {
            log.error("Fallo el envio a la cola 1, el mensaje se envia a la cola 2", e);
            rabbitTemplate.convertAndSend(RabbitMQConfig.COLA_2, mensaje);
        }
    }

    
    public Map<String, Object> consumirCola1() {
        int guardados = 0;
        int conError = 0;
        List<String> procesados = new ArrayList<>();

        Object recibido;
        while ((recibido = rabbitTemplate.receiveAndConvert(RabbitMQConfig.COLA_1)) != null) {
            String mensaje = String.valueOf(recibido);
            try {
                MensajeTicket m = mapper.readValue(mensaje, MensajeTicket.class);
                TicketCola fila = mapear(m);
                repositorio.save(fila);
                guardados++;
                procesados.add(fila.getTicketId());
                log.info("Mensaje del ticket {} guardado en TICKETS_COLA", fila.getTicketId());
            } catch (Exception e) {
                log.error("Mensaje con error, se envia a la cola 2: {}", mensaje, e);
                rabbitTemplate.convertAndSend(RabbitMQConfig.COLA_2, mensaje);
                conError++;
            }
        }

        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("guardadosEnOracle", guardados);
        resultado.put("enviadosACola2", conError);
        resultado.put("ticketsProcesados", procesados);
        return resultado;
    }

    private TicketCola mapear(MensajeTicket m) {
        Ticket t = m.getTicket();
        if (t == null || t.getId() == null) {
            throw new IllegalArgumentException("El mensaje no contiene un ticket valido");
        }
        TicketCola fila = new TicketCola();
        fila.setTicketId(t.getId());
        fila.setEvento(t.getEvento());
        fila.setUsuario(t.getUsuario());
        fila.setTipo(t.getTipo());
        fila.setCantidad(t.getCantidad());
        fila.setPrecio(t.getPrecio());
        fila.setOperacion(m.getOperacion());
        fila.setFechaProceso(LocalDateTime.now());
        return fila;
    }
}
