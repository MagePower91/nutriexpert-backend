package cl.duoc.nutriexpert.registros.service;

import cl.duoc.nutriexpert.registros.client.CatalogoClient;
import cl.duoc.nutriexpert.registros.exception.ConflictoException;
import cl.duoc.nutriexpert.registros.exception.DatoInvalidoException;
import cl.duoc.nutriexpert.registros.exception.RecursoNoEncontradoException;
import cl.duoc.nutriexpert.registros.model.Registro;
import cl.duoc.nutriexpert.registros.repository.RegistroRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

// Regla principal: no perder datos. Nada se borra de la tabla y ningun cambio pisa a otro:
// si el telefono trabajo sobre una version antigua se responde 409 y el decide que hacer.
@Service
public class RegistroService {

    // creado = false cuando el registro ya existia (reintento de la app).
    public record ResultadoGuardar(Registro registro, boolean creado) { }

    private static final long VERSION_INICIAL = 0L;

    private final RegistroRepository repository;
    private final CatalogoClient catalogoClient;

    public RegistroService(RegistroRepository repository, CatalogoClient catalogoClient) {
        this.repository = repository;
        this.catalogoClient = catalogoClient;
    }

    public ResultadoGuardar guardar(Registro registro) {
        if (registro.getUuid() == null || registro.getUuid().isBlank()) {
            throw new DatoInvalidoException("uuid es obligatorio");
        }
        Optional<Registro> existente = repository.findByUuid(registro.getUuid());
        if (existente.isPresent()) {
            return new ResultadoGuardar(reintento(existente.get(), registro), false);
        }

        validarCultivo(registro);
        registro.setId(null);      // el id lo pone la base de datos
        registro.setVersion(null); // y la version, JPA
        registro.setEliminado(false);
        registro.setCultivo(registro.getCultivo().trim());
        registro.setLote(registro.getLote().trim());
        try {
            return new ResultadoGuardar(repository.save(registro), true);
        } catch (DataIntegrityViolationException e) {
            // Dos envios simultaneos del mismo registro: gano el otro.
            Registro ganador = repository.findByUuid(registro.getUuid()).orElseThrow(() -> e);
            return new ResultadoGuardar(reintento(ganador, registro), false);
        }
    }

    // Incluye los eliminados: asi los demas telefonos se enteran de que se borraron.
    public List<Registro> listarPorUsuario(Long usuarioId) {
        return repository.findByUsuarioIdOrderByCreadoEnDesc(usuarioId);
    }

    public Registro buscarPorUuid(String uuid) {
        return repository.findByUuid(uuid)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el registro " + uuid));
    }

    // datos.version es la version que el telefono tenia al editar.
    public Registro actualizar(String uuid, Registro datos) {
        if (datos.getVersion() == null) {
            throw new DatoInvalidoException("version es obligatorio");
        }
        return aplicar(buscarPorUuid(uuid), datos, datos.getVersion());
    }

    public void borrar(String uuid, Long version) {
        Registro actual = buscarPorUuid(uuid);
        if (actual.isEliminado()) {
            return; // reintento de un borrado que ya se habia hecho
        }
        exigirVersion(actual, version);
        actual.setEliminado(true);
        repository.save(actual);
    }

    // El telefono vuelve a enviar un registro nuevo porque no recibio la respuesta.
    // Pudo editarlo entre medio: si nadie mas lo toco, se guarda esa edicion.
    private Registro reintento(Registro actual, Registro datos) {
        return aplicar(actual, datos, VERSION_INICIAL);
    }

    // id, uuid, idLocal, usuarioId y creadoEn no cambian: identifican al registro y a su dueño.
    private Registro aplicar(Registro actual, Registro datos, Long versionConocida) {
        if (!Objects.equals(actual.getUsuarioId(), datos.getUsuarioId())) {
            throw new DatoInvalidoException("El registro pertenece a otro usuario");
        }
        if (!actual.isEliminado() && mismosDatos(actual, datos)) {
            return actual; // reintento: el cambio ya estaba guardado
        }
        exigirVersion(actual, versionConocida);
        if (actual.isEliminado()) {
            throw new ConflictoException("El registro fue eliminado");
        }
        validarCultivo(datos);

        actual.setCultivo(datos.getCultivo().trim());
        actual.setLote(datos.getLote().trim());
        actual.setMetaRendimiento(datos.getMetaRendimiento());
        actual.setEficienciaRiego(datos.getEficienciaRiego());
        actual.setN(datos.getN());
        actual.setP2o5(datos.getP2o5());
        actual.setK2o(datos.getK2o());
        actual.setCao(datos.getCao());
        actual.setMgo(datos.getMgo());
        return repository.save(actual);
    }

    private void exigirVersion(Registro actual, Long versionConocida) {
        if (!Objects.equals(actual.getVersion(), versionConocida)) {
            throw new ConflictoException("El registro cambio en el servidor: version actual " + actual.getVersion());
        }
    }

    private void validarCultivo(Registro registro) {
        String cultivo = registro.getCultivo().trim();
        if (catalogoClient.existeCultivo(cultivo).map(existe -> !existe).orElse(false)) {
            throw new DatoInvalidoException("El cultivo " + cultivo + " no existe en el catalogo");
        }
    }

    private boolean mismosDatos(Registro a, Registro b) {
        return a.getCultivo().equals(b.getCultivo().trim())
                && a.getLote().equals(b.getLote().trim())
                && Objects.equals(a.getMetaRendimiento(), b.getMetaRendimiento())
                && Objects.equals(a.getEficienciaRiego(), b.getEficienciaRiego())
                && Objects.equals(a.getN(), b.getN())
                && Objects.equals(a.getP2o5(), b.getP2o5())
                && Objects.equals(a.getK2o(), b.getK2o())
                && Objects.equals(a.getCao(), b.getCao())
                && Objects.equals(a.getMgo(), b.getMgo());
    }
}
