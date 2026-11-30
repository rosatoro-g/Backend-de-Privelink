package privelink.backend.service;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import privelink.backend.model.Servicio;
import privelink.backend.model.TurnoServicio;
import privelink.backend.model.TurnoServicio.Estado;
import privelink.backend.model.Usuario;
import privelink.backend.repository.UsuarioRepository;

@Service
public class ReservaService {
    private static final ZoneId ZONA = ZoneId.of("America/Santiago");
    private final MongoTemplate mongo;
    private final ServicioService servicios;
    private final UsuarioRepository usuarios;

    public ReservaService(MongoTemplate mongo, ServicioService servicios, UsuarioRepository usuarios) {
        this.mongo = mongo;
        this.servicios = servicios;
        this.usuarios = usuarios;
    }

    public List<Servicio> agregarDisponibilidad(List<Servicio> lista) {
        if (lista.isEmpty()) return lista;
        List<String> ids = lista.stream().map(Servicio::getId).toList();
        Query consulta = query(where("servicioId").in(ids)
                .and("estado").is(Estado.DISPONIBLE)
                .and("fecha").gte(LocalDate.now(ZONA).toString())).with(Sort.by("fecha"));
        consulta.fields().include("servicioId").include("fecha");
        Map<String, String> fechas = new HashMap<>();
        for (TurnoServicio turno : mongo.find(consulta, TurnoServicio.class)) {
            fechas.putIfAbsent(turno.getServicioId(), turno.getFecha());
        }
        lista.forEach(servicio -> servicio.setProximaFechaDisponible(fechas.get(servicio.getId())));
        return lista;
    }

    public List<ReservaRecibida> recibidas(Jwt sesion) {
        if (!"COLABORADOR".equals(sesion.getClaimAsString("rol"))) {
            throw new ResponseStatusException(FORBIDDEN, "Solo los colaboradores pueden consultar solicitudes recibidas.");
        }
        Criteria filtro = where("colaboradorId").is(sesion.getSubject())
                .and("estado").in(Estado.PENDIENTE, Estado.ACEPTADA);
        List<TurnoServicio> turnos = mongo.find(query(filtro).with(Sort.by("fecha")), TurnoServicio.class);
        if (turnos.isEmpty()) return List.of();
        Query consultaServicios = query(where("_id").in(turnos.stream().map(TurnoServicio::getServicioId).distinct().toList())
                .and("propietarioId").is(sesion.getSubject()));
        consultaServicios.fields().include("nombre");
        Map<String, String> nombres = new HashMap<>();
        mongo.find(consultaServicios, Servicio.class)
                .forEach(servicio -> nombres.put(servicio.getId(), servicio.getNombre()));
        return turnos.stream()
                .filter(turno -> nombres.containsKey(turno.getServicioId()))
                .map(turno -> {
                    return new ReservaRecibida(turno.getServicioId(), nombres.get(turno.getServicioId()), turno.getFecha(),
                            turno.getEstado(), turno.getSolicitudId(), turno.getNombreCliente());
                })
                .toList();
    }

    public List<FechaReserva> consultar(String servicioId, Jwt sesion) {
        Servicio servicio = servicios.obtenerPorId(servicioId);
        boolean propietario = esPropietario(servicio, sesion);
        String usuario = sesion.getSubject();
        Criteria filtros = where("servicioId").is(servicioId).and("colaboradorId")
                .is(servicio.getPropietarioId());
        return mongo.find(query(filtros).with(Sort.by("fecha")), TurnoServicio.class).stream()
                .map(turno -> vista(turno, propietario, usuario))
                .filter(Objects::nonNull)
                .toList();
    }

    public void publicar(String servicioId, LocalDate fecha, Jwt sesion) {
        Servicio servicio = exigirPropietario(servicioId, sesion);
        validarFecha(fecha);
        TurnoServicio turno = new TurnoServicio();
        turno.setId(id(servicioId, fecha));
        turno.setServicioId(servicioId);
        turno.setColaboradorId(servicio.getPropietarioId());
        turno.setFecha(fecha.toString());
        turno.setEstado(Estado.DISPONIBLE);
        try {
            mongo.insert(turno);
        } catch (DuplicateKeyException ex) {
            cambiar(where("_id").is(turno.getId()).and("estado").is(Estado.CERRADA)
                    .and("colaboradorId").is(sesion.getSubject()),
                    new Update().set("estado", Estado.DISPONIBLE),
                    "La fecha ya está publicada o tiene una reserva.");
        }
    }

    public void retirar(String servicioId, LocalDate fecha, Jwt sesion) {
        exigirPropietario(servicioId, sesion);
        cambiar(where("_id").is(id(servicioId, fecha)).and("estado").is(Estado.DISPONIBLE)
                .and("colaboradorId").is(sesion.getSubject()),
                new Update().set("estado", Estado.CERRADA),
                "Solo puedes retirar una fecha disponible.");
    }

    public void solicitar(String servicioId, LocalDate fecha, Jwt sesion) {
        if (!"CLIENTE".equals(sesion.getClaimAsString("rol"))) {
            throw new ResponseStatusException(FORBIDDEN, "Solo los clientes pueden solicitar reservas.");
        }
        Servicio servicio = servicios.obtenerPorId(servicioId);
        validarFecha(fecha);
        String usuario = sesion.getSubject();
        String nombre = usuarios.findById(usuario).map(Usuario::getNombre).orElse("Cliente");
        cambiar(where("_id").is(id(servicioId, fecha)).and("estado").is(Estado.DISPONIBLE)
                .and("colaboradorId").is(servicio.getPropietarioId())
                .and("clientesRechazados").ne(usuario),
                new Update().set("estado", Estado.PENDIENTE).set("clienteId", usuario)
                        .set("nombreCliente", nombre).set("solicitudId", UUID.randomUUID().toString()),
                "Esa fecha ya no está disponible para tu cuenta.");
    }

    public void responder(String servicioId, LocalDate fecha, String solicitudId,
                          boolean acepta, Jwt sesion) {
        exigirPropietario(servicioId, sesion);
        if (acepta) validarFecha(fecha);
        Criteria solicitudPendiente = where("_id").is(id(servicioId, fecha))
                .and("colaboradorId").is(sesion.getSubject())
                .and("estado").is(Estado.PENDIENTE).and("solicitudId").is(solicitudId);
        if (acepta) {
            cambiar(solicitudPendiente, new Update().set("estado", Estado.ACEPTADA),
                    "La solicitud ya fue respondida.");
            return;
        }
        TurnoServicio turno = mongo.findOne(query(solicitudPendiente), TurnoServicio.class);
        if (turno == null) throw new ResponseStatusException(CONFLICT, "La solicitud ya fue respondida.");
        cambiar(solicitudPendiente,
                new Update().set("estado", Estado.DISPONIBLE).addToSet("clientesRechazados", turno.getClienteId())
                        .unset("clienteId").unset("nombreCliente").unset("solicitudId"),
                "La solicitud ya fue respondida.");
    }

    private FechaReserva vista(TurnoServicio turno, boolean propietario, String usuario) {
        Estado estado = turno.getEstado();
        if (propietario) {
            if (estado == Estado.CERRADA || (estado == Estado.DISPONIBLE && paso(turno.getFecha()))) return null;
            return new FechaReserva(turno.getFecha(), estado, turno.getSolicitudId(), turno.getNombreCliente());
        }
        if (usuario.equals(turno.getClienteId())) {
            return new FechaReserva(turno.getFecha(), estado, null, null);
        }
        if (turno.getClientesRechazados().contains(usuario)) {
            return new FechaReserva(turno.getFecha(), Estado.RECHAZADA, null, null);
        }
        if (estado == Estado.DISPONIBLE && !paso(turno.getFecha())) {
            return new FechaReserva(turno.getFecha(), estado, null, null);
        }
        return null;
    }

    private Servicio exigirPropietario(String id, Jwt sesion) {
        Servicio servicio = servicios.obtenerPorId(id);
        if (!esPropietario(servicio, sesion)) {
            throw new ResponseStatusException(FORBIDDEN, "Solo el dueño del servicio puede gestionar sus fechas.");
        }
        return servicio;
    }

    private boolean esPropietario(Servicio servicio, Jwt sesion) {
        return "COLABORADOR".equals(sesion.getClaimAsString("rol")) &&
                sesion.getSubject().equals(servicio.getPropietarioId());
    }

    private void cambiar(Criteria filtro, Update cambios, String mensaje) {
        if (mongo.updateFirst(query(filtro), cambios, TurnoServicio.class).getMatchedCount() == 0) {
            throw new ResponseStatusException(CONFLICT, mensaje);
        }
    }

    private static void validarFecha(LocalDate fecha) {
        LocalDate hoy = LocalDate.now(ZONA);
        if (fecha.isBefore(hoy) || fecha.isAfter(hoy.plusYears(1))) {
            throw new ResponseStatusException(BAD_REQUEST, "Elige una fecha entre hoy y un año desde hoy.");
        }
    }

    private static boolean paso(String fecha) {
        return LocalDate.parse(fecha).isBefore(LocalDate.now(ZONA));
    }

    private static String id(String servicioId, LocalDate fecha) {
        return servicioId + ":" + fecha;
    }

    public record FechaReserva(String fecha, Estado estado, String solicitudId, String nombreCliente) {}

    public record ReservaRecibida(String servicioId, String nombreServicio, String fecha, Estado estado,
                                  String solicitudId, String nombreCliente) {}
}
