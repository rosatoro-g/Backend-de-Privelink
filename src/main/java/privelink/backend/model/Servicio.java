package privelink.backend.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Document(collection = "servicios")
public class Servicio {

    @Id
    private String id;

    // Usuario real dueño del servicio.
    // Se obtiene automáticamente desde el JWT.
    private String propietarioId;

    // ID del perfil visual de PrivéLink.
    private String perfilId;
    private String nombrePublicoColaborador;
    private String fotoPublicaColaborador;
    private String descripcionPublicaColaborador;
    private Integer edadPublicaColaborador;

    @Transient
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String proximaFechaDisponible;

    private String nombre;
    private String categoria;
    private String descripcion;
    private Integer precio;
    private String ubicacion;
    private String imagen;
}
