
package com.orientapsi.bean;

import com.orientapsi.dao.HorarioDAO;
import com.orientapsi.model.PsicologoOpcionDTO;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

import java.util.List;

@Named("horarioBean")
@RequestScoped
public class HorarioBean {

    @Inject
    private LoginBean loginBean;

    private final HorarioDAO horarioDAO = new HorarioDAO();

    private int idPsicologo;

    private String fecha;

    private String horaInicio;

    private String horaFin;

    private String modalidad;

    // =========================================
    // VERIFICAR ACCESO DE ADMINISTRADOR
    // =========================================

    public String verificarAcceso() {

        if (loginBean == null
                || loginBean.getUsuarioLogueado() == null) {

            return "index?faces-redirect=true";
        }

        if (!loginBean.isAdministrador()) {

            return "index?faces-redirect=true";
        }

        return null;
    }

    // =========================================
    // LISTAR PSICOLOGOS ACTIVOS
    // =========================================

    public List<PsicologoOpcionDTO> getPsicologos() {

        if (loginBean == null
                || loginBean.getUsuarioLogueado() == null
                || !loginBean.isAdministrador()) {

            return List.of();
        }

        return horarioDAO.obtenerPsicologosActivos();
    }

    // =========================================
    // GUARDAR HORARIO
    // =========================================

    public String guardar() {

        // 1. VALIDAR SESION

        if (loginBean == null
                || loginBean.getUsuarioLogueado() == null
                || !loginBean.isAdministrador()) {

            return "index?faces-redirect=true";
        }

        // 2. VALIDAR CAMPOS

        if (idPsicologo <= 0
                || fecha == null
                || fecha.isBlank()
                || horaInicio == null
                || horaInicio.isBlank()
                || horaFin == null
                || horaFin.isBlank()
                || modalidad == null
                || modalidad.isBlank()) {

            return resultado("campos");
        }

        try {

            // 3. CONVERTIR FECHA Y HORAS

            LocalDate fechaHorario =
                    LocalDate.parse(fecha.trim());

            LocalTime inicio =
                    LocalTime.parse(horaInicio.trim());

            LocalTime fin =
                    LocalTime.parse(horaFin.trim());

            // 4. VALIDAR PSICOLOGO ACTIVO

            if (!horarioDAO.psicologoExisteActivo(idPsicologo)) {

                return resultado("psicologo");
            }

            // 5. VALIDAR MODALIDAD

            String modalidadValidada =
                    modalidad.trim().toUpperCase();

            if (!modalidadValidada.equals("VIRTUAL")
                    && !modalidadValidada.equals("PRESENCIAL")
                    && !modalidadValidada.equals("AMBAS")) {

                return resultado("modalidad");
            }

            // 6. REGISTRO TRANSACCIONAL
            // El DAO valida fecha, horas, cruces y estado.
            // No ejecutar existeCruceHorario() por separado.

            String estadoRegistro =
                    horarioDAO.registrarHorarioSeguro(
                            idPsicologo,
                            fechaHorario,
                            inicio,
                            fin,
                            modalidadValidada
                    );

            // 7. PROCESAR RESULTADO

            return resultado(estadoRegistro);

        } catch (DateTimeParseException e) {

            return resultado("formato");

        } catch (Exception e) {

            System.err.println(
                    "Error en HorarioBean: " + e.getMessage()
            );

            e.printStackTrace();

            return resultado("error");
        }
    }

    // =========================================
    // PROCESAR RESULTADOS
    // =========================================

    private String resultado(String codigo) {

        return "crear_horario?faces-redirect=true&resultado="
                + codigo;
    }

    // =========================================
    // GETTERS Y SETTERS
    // =========================================

    public int getIdPsicologo() {
        return idPsicologo;
    }

    public void setIdPsicologo(int idPsicologo) {
        this.idPsicologo = idPsicologo;
    }

    public String getFecha() {
        return fecha;
    }

    public void setFecha(String fecha) {
        this.fecha = fecha;
    }

    public String getHoraInicio() {
        return horaInicio;
    }

    public void setHoraInicio(String horaInicio) {
        this.horaInicio = horaInicio;
    }

    public String getHoraFin() {
        return horaFin;
    }

    public void setHoraFin(String horaFin) {
        this.horaFin = horaFin;
    }

    public String getModalidad() {
        return modalidad;
    }

    public void setModalidad(String modalidad) {
        this.modalidad = modalidad;
    }
}
