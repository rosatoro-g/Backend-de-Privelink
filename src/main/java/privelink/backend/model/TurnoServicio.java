package privelink.backend.model;

import java.util.ArrayList;
import java.util.List;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Getter
@Setter
@Document(collection = "turnos_servicio")
public class TurnoServicio {
    @Id
    private String id;
    private String servicioId;
    private String colaboradorId;
    private String fecha;
    private Estado estado;
    private String solicitudId;
    private String clienteId;
    private String nombreCliente;
    private List<String> clientesRechazados = new ArrayList<>();

    public enum Estado {
        DISPONIBLE, PENDIENTE, ACEPTADA, RECHAZADA, CERRADA
    }
}
