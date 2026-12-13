package cl.duoc.tickets.model;

public class MensajeTicket {

    private String operacion;
    private Ticket ticket;

    public MensajeTicket() {
    }

    public MensajeTicket(String operacion, Ticket ticket) {
        this.operacion = operacion;
        this.ticket = ticket;
    }

    public String getOperacion() { return operacion; }
    public void setOperacion(String operacion) { this.operacion = operacion; }

    public Ticket getTicket() { return ticket; }
    public void setTicket(Ticket ticket) { this.ticket = ticket; }
}
