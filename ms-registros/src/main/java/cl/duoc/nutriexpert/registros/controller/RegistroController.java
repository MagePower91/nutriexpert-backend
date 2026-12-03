package cl.duoc.nutriexpert.registros.controller;

import cl.duoc.nutriexpert.registros.model.Registro;
import cl.duoc.nutriexpert.registros.service.RegistroService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/registros")
public class RegistroController {

    private final RegistroService service;

    public RegistroController(RegistroService service) {
        this.service = service;
    }

    // 201 si se creo; 200 si ya existia (la app reintento); 409 si otro telefono lo cambio entre medio.
    @PostMapping
    public ResponseEntity<Registro> guardar(@Valid @RequestBody Registro registro) {
        RegistroService.ResultadoGuardar resultado = service.guardar(registro);
        HttpStatus estado = resultado.creado() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(resultado.registro());
    }

    @GetMapping
    public List<Registro> listar(@RequestParam Long usuarioId) {
        return service.listarPorUsuario(usuarioId);
    }

    @GetMapping("/{uuid}")
    public Registro buscar(@PathVariable String uuid) {
        return service.buscarPorUuid(uuid);
    }

    // 200 actualizado · 400 datos invalidos · 404 no existe · 409 otro telefono lo cambio antes
    @PutMapping("/{uuid}")
    public Registro actualizar(@PathVariable String uuid, @Valid @RequestBody Registro registro) {
        return service.actualizar(uuid, registro);
    }

    // Borrado logico: queda en la base con eliminado = true.
    // 204 borrado · 404 no existe · 409 otro telefono lo cambio antes
    @DeleteMapping("/{uuid}")
    public ResponseEntity<Void> borrar(@PathVariable String uuid, @RequestParam Long version) {
        service.borrar(uuid, version);
        return ResponseEntity.noContent().build();
    }
}
