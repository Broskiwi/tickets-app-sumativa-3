package cl.duoc.tickets.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Declara los dos servicios de colas del sistema.
 *
 * Cola 1: recibe los datos de todos los tickets.
 * Cola 2: almacena todos los mensajes con errores. Se alimenta de dos formas,
 *         desde la aplicacion (cuando falla el envio o el procesamiento de un
 *         mensaje) y desde RabbitMQ mediante el Dead Letter Exchange asociado
 *         a la cola 1.
 */
@Configuration
public class RabbitMQConfig {

    public static final String COLA_1 = "tickets.cola1";
    public static final String COLA_2 = "tickets.cola2";
    public static final String DLX_EXCHANGE = "tickets.dlx";
    public static final String DLX_ROUTING_KEY = "tickets.error";

    @Bean
    public Queue cola1() {
        return QueueBuilder.durable(COLA_1)
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", DLX_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue cola2() {
        return QueueBuilder.durable(COLA_2).build();
    }

    @Bean
    public DirectExchange dlxExchange() {
        return new DirectExchange(DLX_EXCHANGE);
    }

    @Bean
    public Binding dlxBinding() {
        return BindingBuilder.bind(cola2()).to(dlxExchange()).with(DLX_ROUTING_KEY);
    }
}
