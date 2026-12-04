package cl.duoc.nutriexpert.registros.service;

import cl.duoc.nutriexpert.registros.client.CatalogoClient;
import cl.duoc.nutriexpert.registros.exception.ConflictoException;
import cl.duoc.nutriexpert.registros.exception.DatoInvalidoException;
import cl.duoc.nutriexpert.registros.exception.RecursoNoEncontradoException;
import cl.duoc.nutriexpert.registros.model.Registro;
import cl.duoc.nutriexpert.registros.repository.RegistroRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistroServiceTest {

    private static final String UUID = "a1b2-prueba";

    @Mock
    private RegistroRepository repository;

    @Mock
    private CatalogoClient catalogoClient;

    @InjectMocks
    private RegistroService service;

    private Registro registro() {
        Registro r = new Registro();
        r.setUuid(UUID);
        r.setVersion(0L);
        r.setIdLocal(7L);
        r.setUsuarioId(1L);
        r.setCultivo("Palto");
        r.setLote(" L-01 ");
        r.setMetaRendimiento(12.0);
        r.setEficienciaRiego(85.0);
        r.setN(84.7);
        r.setP2o5(28.2);
        r.setK2o(112.9);
        r.setCao(42.4);
        r.setMgo(21.2);
        r.setCreadoEn(1795600000000L);
        return r;
    }

    // Registro que ya esta en la base, en la version indicada.
    private Registro enServidor(long version) {
        Registro r = registro();
        r.setId(15L);
        r.setLote("L-01");
        r.setVersion(version);
        when(repository.findByUuid(UUID)).thenReturn(Optional.of(r));
        return r;
    }

    private void guardarDevuelveLoMismo() {
        when(repository.save(any(Registro.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    // ---------- Crear ----------

    @Test
    void guardarNuevoLoCreaYLimpiaElLote() {
        when(repository.findByUuid(UUID)).thenReturn(Optional.empty());
        when(catalogoClient.existeCultivo("Palto")).thenReturn(Optional.of(true));
        guardarDevuelveLoMismo();

        RegistroService.ResultadoGuardar resultado = service.guardar(registro());

        assertTrue(resultado.creado());
        assertEquals("L-01", resultado.registro().getLote());
    }

    @Test
    void guardarSinUuidSeRechaza() {
        Registro r = registro();
        r.setUuid(" ");

        assertThrows(DatoInvalidoException.class, () -> service.guardar(r));
        verify(repository, never()).save(any());
    }

    @Test
    void mismoIdLocalDesdeOtroTelefonoSeGuardaIgual() {
        // Los dos telefonos tienen un registro numero 7, pero el uuid es distinto.
        Registro otro = registro();
        otro.setUuid("otro-telefono");
        otro.setCultivo("Tomate");
        when(repository.findByUuid("otro-telefono")).thenReturn(Optional.empty());
        when(catalogoClient.existeCultivo("Tomate")).thenReturn(Optional.of(true));
        guardarDevuelveLoMismo();

        assertTrue(service.guardar(otro).creado());
    }

    @Test
    void reintentoIgualDevuelveElExistenteSinDuplicar() {
        Registro existente = enServidor(3);

        RegistroService.ResultadoGuardar resultado = service.guardar(registro());

        assertFalse(resultado.creado());
        assertSame(existente, resultado.registro());
        verify(repository, never()).save(any());
    }

    @Test
    void reintentoEditadoEntreMedioGuardaLaEdicion() {
        enServidor(0);
        when(catalogoClient.existeCultivo("Palto")).thenReturn(Optional.of(true));
        guardarDevuelveLoMismo();
        Registro editado = registro();
        editado.setLote("L-99");

        assertEquals("L-99", service.guardar(editado).registro().getLote());
    }

    @Test
    void guardarConCultivoQueNoEstaEnElCatalogoLanzaError() {
        Registro r = registro();
        r.setCultivo("Frutilla");
        when(repository.findByUuid(UUID)).thenReturn(Optional.empty());
        when(catalogoClient.existeCultivo("Frutilla")).thenReturn(Optional.of(false));

        assertThrows(DatoInvalidoException.class, () -> service.guardar(r));
        verify(repository, never()).save(any());
    }

    @Test
    void guardarSinRespuestaDelCatalogoAceptaElRegistro() {
        when(repository.findByUuid(UUID)).thenReturn(Optional.empty());
        when(catalogoClient.existeCultivo("Palto")).thenReturn(Optional.empty());
        guardarDevuelveLoMismo();

        assertTrue(service.guardar(registro()).creado());
    }

    @Test
    void listarPorUsuarioDelegaEnElRepositorio() {
        when(repository.findByUsuarioIdOrderByCreadoEnDesc(1L)).thenReturn(List.of(registro()));

        assertEquals(1, service.listarPorUsuario(1L).size());
    }

    // ---------- Actualizar ----------

    @Test
    void actualizarCambiaLosDatosYConservaLaIdentidad() {
        enServidor(2);
        when(catalogoClient.existeCultivo("Palto")).thenReturn(Optional.of(true));
        guardarDevuelveLoMismo();
        Registro cambios = registro();
        cambios.setVersion(2L);
        cambios.setIdLocal(999L); // no puede cambiar
        cambios.setLote(" L-02 ");
        cambios.setMetaRendimiento(14.0);

        Registro resultado = service.actualizar(UUID, cambios);

        assertEquals(15L, resultado.getId());
        assertEquals(7L, resultado.getIdLocal());
        assertEquals("L-02", resultado.getLote());
        assertEquals(14.0, resultado.getMetaRendimiento());
    }

    @Test
    void actualizarSobreUnaVersionAntiguaEsConflictoYNoPisaNada() {
        Registro actual = enServidor(2);
        Registro cambios = registro();
        cambios.setVersion(1L);
        cambios.setLote("L-02");

        assertThrows(ConflictoException.class, () -> service.actualizar(UUID, cambios));
        assertEquals("L-01", actual.getLote());
        verify(repository, never()).save(any());
    }

    @Test
    void reintentarUnaActualizacionYaGuardadaNoEsConflicto() {
        Registro actual = enServidor(2);
        Registro mismoCambio = registro();
        mismoCambio.setVersion(1L); // el telefono no alcanzo a recibir la version 2

        assertSame(actual, service.actualizar(UUID, mismoCambio));
    }

    @Test
    void actualizarUnoEliminadoEsConflicto() {
        enServidor(2).setEliminado(true);
        Registro cambios = registro();
        cambios.setVersion(2L);

        assertThrows(ConflictoException.class, () -> service.actualizar(UUID, cambios));
    }

    @Test
    void actualizarElRegistroDeOtroUsuarioSeRechaza() {
        enServidor(0);
        Registro cambios = registro();
        cambios.setUsuarioId(2L);

        assertThrows(DatoInvalidoException.class, () -> service.actualizar(UUID, cambios));
    }

    @Test
    void actualizarSinVersionSeRechaza() {
        Registro cambios = registro();
        cambios.setVersion(null);

        assertThrows(DatoInvalidoException.class, () -> service.actualizar(UUID, cambios));
    }

    @Test
    void actualizarInexistenteLanza404() {
        when(repository.findByUuid("nada")).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> service.actualizar("nada", registro()));
    }

    // ---------- Borrar ----------

    @Test
    void borrarLoMarcaEliminadoPeroNoLoQuitaDeLaBase() {
        Registro actual = enServidor(2);

        service.borrar(UUID, 2L);

        assertTrue(actual.isEliminado());
        verify(repository).save(actual);
        verify(repository, never()).delete(any());
    }

    @Test
    void borrarUnoQueOtroEditoEsConflicto() {
        Registro actual = enServidor(3);

        assertThrows(ConflictoException.class, () -> service.borrar(UUID, 2L));
        assertFalse(actual.isEliminado());
    }

    @Test
    void repetirElBorradoNoFalla() {
        enServidor(3).setEliminado(true);

        service.borrar(UUID, 2L);

        verify(repository, never()).save(any());
    }

    @Test
    void borrarInexistenteLanza404() {
        when(repository.findByUuid("nada")).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> service.borrar("nada", 0L));
    }
}
