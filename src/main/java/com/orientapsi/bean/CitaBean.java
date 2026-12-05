
package com.orientapsi.bean;

import com.orientapsi.dao.CitaDAO;
import com.orientapsi.dao.HorarioDAO;
import com.orientapsi.model.Cita;
import com.orientapsi.model.HorarioDTO;
import com.orientapsi.model.Usuario;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import java.util.List;

@Named("citaBean")
@RequestScoped
public class CitaBean {

    @Inject
    private LoginBean loginBean;

    private final CitaDAO citaDAO = new CitaDAO();
    private final HorarioDAO horarioDAO = new HorarioDAO();

    // =========================================
    // DATOS DE RESERVA DEL PACIENTE
    // =========================================

    private int idHorario;
    private String motivoConsulta;

    // =========================================
    // VERIFICAR ADMINISTRADOR
    // =========================================

    private boolean esAdministrador() {

        return loginBean != null
                && loginBean.getUsuarioLogueado() != null
                && loginBean.isAdministrador();
    }

    // =========================================
    // VERIFICAR PACIENTE
    // =========================================

    private boolean esPaciente() {

        return loginBean != null
                && loginBean.getUsuarioLogueado() != null
                && loginBean.isPaciente();
    }

    // =========================================
    // CITAS PARA ADMINISTRACIÓN
    // =========================================

    public List<Cita> getCitasPendientes() {

        if (!esAdministrador()) {
            return List.of();
        }

        return citaDAO.obtenerCitasPendientes();
    }

    // =========================================
    // OBTENER HORARIOS DISPONIBLES
    // PARA EL PACIENTE
    // =========================================

    public List<HorarioDTO> getHorariosDisponibles() {

        if (!esPaciente()) {
            return List.of();
        }

        return horarioDAO.obtenerHorariosDisponibles();
    }

    // =========================================
    // OBTENER HISTORIAL DEL PACIENTE
    // =========================================

    public List<Cita> getMisCitas() {

        if (!esPaciente()) {
            return List.of();
        }

        Usuario usuario = loginBean.getUsuarioLogueado();

        return citaDAO.obtenerCitasPorUsuario(
                usuario.getIdUsuario()
        );
    }

    // =========================================
    // REGISTRAR RESERVA
    // =========================================

    public String reservar() {

        // Verificar sesión y rol

        if (!esPaciente()) {
            return "index?faces-redirect=true";
        }

        // Validar horario

        if (idHorario <= 0) {

            return "paciente?faces-redirect=true"
                    + "&reserva=campos";
        }

        // Validar motivo

        if (motivoConsulta == null
                || motivoConsulta.trim().isEmpty()
                || motivoConsulta.trim().length() > 500) {

            return "paciente?faces-redirect=true"
                    + "&reserva=motivo";
        }

        try {

            Usuario usuario = loginBean.getUsuarioLogueado();

            // Obtener ID real del paciente

            int idPaciente =
                    citaDAO.obtenerIdPacientePorUsuario(
                            usuario.getIdUsuario()
                    );

            if (idPaciente <= 0) {

                return "paciente?faces-redirect=true"
                        + "&reserva=error";
            }

            // Registrar cita y ocupar horario
            // mediante la transacción del DAO.

            boolean registrado = citaDAO.registrarCita(
                    idPaciente,
                    idHorario,
                    motivoConsulta.trim()
            );

            if (registrado) {

                limpiarReserva();

                return "paciente?faces-redirect=true"
                        + "&reserva=success";
            }

            return "paciente?faces-redirect=true"
                    + "&reserva=error";

        } catch (Exception e) {

            System.err.println(
                    "Error al reservar cita: "
                            + e.getMessage()
            );

            e.printStackTrace();

            return "paciente?faces-redirect=true"
                    + "&reserva=error";
        }
    }

    // =========================================
    // LIMPIAR DATOS DE RESERVA
    // =========================================

    private void limpiarReserva() {

        idHorario = 0;
        motivoConsulta = null;
    }

    // =========================================
    // APROBAR CITA
    // =========================================

    public String aprobar(int idCita) {

        if (!esAdministrador()) {
            return "index?faces-redirect=true";
        }

        if (idCita <= 0) {
            return redirigirConResultado("error");
        }

        try {

            boolean exito = citaDAO.confirmarCita(idCita);

            if (exito) {
                return redirigirConResultado("aprobada");
            }

            return redirigirConResultado("no-disponible");

        } catch (Exception e) {

            System.err.println(
                    "Error al aprobar cita: " + e.getMessage()
            );

            e.printStackTrace();

            return redirigirConResultado("error");
        }
    }

    // =========================================
    // CANCELAR CITA
    // =========================================

    public String cancelar(int idCita) {

        if (!esAdministrador()) {
            return "index?faces-redirect=true";
        }

        if (idCita <= 0) {
            return redirigirConResultado("error");
        }

        try {

            boolean exito = citaDAO.cancelarCita(idCita);

            if (exito) {
                return redirigirConResultado("cancelada");
            }

            return redirigirConResultado("no-disponible");

        } catch (Exception e) {

            System.err.println(
                    "Error al cancelar cita: " + e.getMessage()
            );

            e.printStackTrace();

            return redirigirConResultado("error");
        }
    }

    // =========================================
    // REDIRECCIÓN ADMINISTRATIVA
    // =========================================

    private String redirigirConResultado(String resultado) {

        return "admin?faces-redirect=true&cita=" + resultado;
    }

    // =========================================
    // GETTERS Y SETTERS
    // =========================================

    public int getIdHorario() {
        return idHorario;
    }

    public void setIdHorario(int idHorario) {
        this.idHorario = idHorario;
    }

    public String getMotivoConsulta() {
        return motivoConsulta;
    }

    public void setMotivoConsulta(String motivoConsulta) {
        this.motivoConsulta = motivoConsulta;
    }
}
