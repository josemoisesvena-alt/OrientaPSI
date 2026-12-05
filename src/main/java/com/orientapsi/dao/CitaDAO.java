
package com.orientapsi.dao;

import com.orientapsi.config.ConexionBD;
import com.orientapsi.model.Cita;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class CitaDAO {

    // =========================================================
    // OBTENER CITAS PARA ADMINISTRACION
    // PENDIENTES Y CONFIRMADAS
    // =========================================================

    public List<Cita> obtenerCitasPendientes() {

        List<Cita> lista = new ArrayList<>();

        String sql =
                "SELECT " +
                        "c.id_cita, " +
                        "c.id_paciente, " +
                        "c.motivo_consulta, " +
                        "c.estado, " +
                        "TIMESTAMP(h.fecha, h.hora_inicio) AS fecha_hora, " +
                        "uPsi.nombres AS nombre_psicologo, " +
                        "uPsi.apellidos AS apellido_psicologo, " +
                        "uPac.nombres AS nombre_paciente, " +
                        "uPac.apellidos AS apellido_paciente " +
                        "FROM CITA c " +
                        "INNER JOIN HORARIO h ON c.id_horario = h.id_horario " +
                        "INNER JOIN PSICOLOGO p ON h.id_psicologo = p.id_psicologo " +
                        "INNER JOIN USUARIO uPsi ON p.id_usuario = uPsi.id_usuario " +
                        "INNER JOIN PACIENTE pa ON c.id_paciente = pa.id_paciente " +
                        "INNER JOIN USUARIO uPac ON pa.id_usuario = uPac.id_usuario " +
                        "WHERE c.estado IN ('PENDIENTE', 'CONFIRMADA') " +
                        "ORDER BY h.fecha ASC, h.hora_inicio ASC";

        try (Connection con = ConexionBD.getConexion()) {

            if (con == null) {
                return lista;
            }

            try (PreparedStatement ps = con.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {
                    lista.add(mapearCita(rs));
                }
            }

        } catch (SQLException e) {
            System.err.println("Error al obtener citas administrativas: "
                    + e.getMessage());
            e.printStackTrace();
        }

        return lista;
    }

    // =========================================================
    // OBTENER ID DEL PACIENTE MEDIANTE ID DE USUARIO
    // =========================================================

    public int obtenerIdPacientePorUsuario(int idUsuario) {

        if (idUsuario <= 0) {
            return -1;
        }

        String sql =
                "SELECT id_paciente " +
                        "FROM PACIENTE " +
                        "WHERE id_usuario = ?";

        try (Connection con = ConexionBD.getConexion()) {

            if (con == null) {
                return -1;
            }

            try (PreparedStatement ps = con.prepareStatement(sql)) {

                ps.setInt(1, idUsuario);

                try (ResultSet rs = ps.executeQuery()) {

                    if (rs.next()) {
                        return rs.getInt("id_paciente");
                    }
                }
            }

        } catch (SQLException e) {
            System.err.println("Error al obtener paciente: "
                    + e.getMessage());
            e.printStackTrace();
        }

        return -1;
    }

    // =========================================================
    // REGISTRAR NUEVA RESERVA DEL PACIENTE
    // ESTADO INICIAL: PENDIENTE
    // BLOQUEO TRANSACCIONAL DEL HORARIO
    // =========================================================

    public boolean registrarCita(
            int idPaciente,
            int idHorario,
            String motivoConsulta) {

        if (idPaciente <= 0 ||
                idHorario <= 0 ||
                motivoConsulta == null ||
                motivoConsulta.trim().isEmpty()) {
            return false;
        }

        String motivo = motivoConsulta.trim();

        if (motivo.length() > 500) {
            return false;
        }

        Connection con = null;
        Boolean autoCommitOriginal = null;

        try {

            con = ConexionBD.getConexion();

            if (con == null) {
                return false;
            }

            autoCommitOriginal = con.getAutoCommit();
            con.setAutoCommit(false);

            // 1. VERIFICAR QUE EL PACIENTE EXISTA

            String sqlPaciente =
                    "SELECT id_paciente " +
                            "FROM PACIENTE " +
                            "WHERE id_paciente = ? " +
                            "FOR UPDATE";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlPaciente)) {

                ps.setInt(1, idPaciente);

                try (ResultSet rs = ps.executeQuery()) {

                    if (!rs.next()) {
                        con.rollback();
                        return false;
                    }
                }
            }

            // 2. BLOQUEAR Y VERIFICAR EL HORARIO

            String sqlHorario =
                    "SELECT fecha, hora_inicio, estado " +
                            "FROM HORARIO " +
                            "WHERE id_horario = ? " +
                            "FOR UPDATE";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlHorario)) {

                ps.setInt(1, idHorario);

                try (ResultSet rs = ps.executeQuery()) {

                    if (!rs.next()) {
                        con.rollback();
                        return false;
                    }

                    String estado = rs.getString("estado");

                    if (!"DISPONIBLE".equalsIgnoreCase(estado)) {
                        con.rollback();
                        return false;
                    }

                    // 3. VALIDAR QUE EL HORARIO NO HAYA VENCIDO

                    LocalDateTime fechaHora =
                            rs.getDate("fecha").toLocalDate()
                                    .atTime(
                                            rs.getTime("hora_inicio")
                                                    .toLocalTime()
                                    );

                    if (!fechaHora.isAfter(LocalDateTime.now())) {
                        con.rollback();
                        return false;
                    }
                }
            }

            // 4. REGISTRAR LA CITA COMO PENDIENTE

            String sqlCita =
                    "INSERT INTO CITA " +
                            "(id_paciente, id_horario, motivo_consulta, estado) " +
                            "VALUES (?, ?, ?, 'PENDIENTE')";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlCita)) {

                ps.setInt(1, idPaciente);
                ps.setInt(2, idHorario);
                ps.setString(3, motivo);

                int filas = ps.executeUpdate();

                if (filas != 1) {
                    con.rollback();
                    return false;
                }
            }

            // 5. MARCAR EL HORARIO COMO OCUPADO

            String sqlOcupar =
                    "UPDATE HORARIO " +
                            "SET estado = 'OCUPADO' " +
                            "WHERE id_horario = ? " +
                            "AND estado = 'DISPONIBLE'";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlOcupar)) {

                ps.setInt(1, idHorario);

                int filas = ps.executeUpdate();

                if (filas != 1) {
                    con.rollback();
                    return false;
                }
            }

            // 6. CONFIRMAR TRANSACCION

            con.commit();

            return true;

        } catch (SQLException e) {

            if (con != null) {
                try {
                    con.rollback();
                } catch (SQLException rollbackError) {
                    System.err.println(
                            "Error al revertir reserva: "
                                    + rollbackError.getMessage()
                    );
                }
            }

            System.err.println("Error al registrar cita: "
                    + e.getMessage());

            e.printStackTrace();

            return false;

        } finally {
            cerrarConexion(con, autoCommitOriginal);
        }
    }

    // =========================================================
    // CONFIRMAR CITA
    // =========================================================

    public boolean confirmarCita(int idCita) {

        if (idCita <= 0) {
            return false;
        }

        Connection con = null;
        Boolean autoCommitOriginal = null;

        try {

            con = ConexionBD.getConexion();

            if (con == null) {
                return false;
            }

            autoCommitOriginal = con.getAutoCommit();
            con.setAutoCommit(false);

            int idHorario = -1;

            // 1. BLOQUEAR CITA

            String sqlBuscar =
                    "SELECT id_horario " +
                            "FROM CITA " +
                            "WHERE id_cita = ? " +
                            "AND estado = 'PENDIENTE' " +
                            "FOR UPDATE";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlBuscar)) {

                ps.setInt(1, idCita);

                try (ResultSet rs = ps.executeQuery()) {

                    if (rs.next()) {
                        idHorario = rs.getInt("id_horario");
                    }
                }
            }

            if (idHorario <= 0) {
                con.rollback();
                return false;
            }

            // 2. VERIFICAR HORARIO

            String sqlHorario =
                    "SELECT estado " +
                            "FROM HORARIO " +
                            "WHERE id_horario = ? " +
                            "FOR UPDATE";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlHorario)) {

                ps.setInt(1, idHorario);

                try (ResultSet rs = ps.executeQuery()) {

                    if (!rs.next() ||
                            !"OCUPADO".equalsIgnoreCase(
                                    rs.getString("estado"))) {

                        con.rollback();
                        return false;
                    }
                }
            }

            // 3. CONFIRMAR CITA

            String sqlConfirmar =
                    "UPDATE CITA " +
                            "SET estado = 'CONFIRMADA' " +
                            "WHERE id_cita = ? " +
                            "AND id_horario = ? " +
                            "AND estado = 'PENDIENTE'";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlConfirmar)) {

                ps.setInt(1, idCita);
                ps.setInt(2, idHorario);

                if (ps.executeUpdate() != 1) {
                    con.rollback();
                    return false;
                }
            }

            con.commit();

            return true;

        } catch (SQLException e) {

            if (con != null) {
                try {
                    con.rollback();
                } catch (SQLException ex) {
                    ex.printStackTrace();
                }
            }

            System.err.println("Error al confirmar cita: "
                    + e.getMessage());

            e.printStackTrace();

            return false;

        } finally {
            cerrarConexion(con, autoCommitOriginal);
        }
    }

    // =========================================================
    // CANCELAR CITA Y LIBERAR HORARIO
    // =========================================================

    public boolean cancelarCita(int idCita) {

        if (idCita <= 0) {
            return false;
        }

        Connection con = null;
        Boolean autoCommitOriginal = null;

        try {

            con = ConexionBD.getConexion();

            if (con == null) {
                return false;
            }

            autoCommitOriginal = con.getAutoCommit();
            con.setAutoCommit(false);

            int idHorario = -1;

            // 1. BUSCAR Y BLOQUEAR LA CITA

            String sqlBuscar =
                    "SELECT id_horario " +
                            "FROM CITA " +
                            "WHERE id_cita = ? " +
                            "AND estado IN ('PENDIENTE', 'CONFIRMADA') " +
                            "FOR UPDATE";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlBuscar)) {

                ps.setInt(1, idCita);

                try (ResultSet rs = ps.executeQuery()) {

                    if (rs.next()) {
                        idHorario = rs.getInt("id_horario");
                    }
                }
            }

            if (idHorario <= 0) {
                con.rollback();
                return false;
            }

            // 2. BLOQUEAR Y VERIFICAR EL HORARIO

            String sqlBloquear =
                    "SELECT estado " +
                            "FROM HORARIO " +
                            "WHERE id_horario = ? " +
                            "FOR UPDATE";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlBloquear)) {

                ps.setInt(1, idHorario);

                try (ResultSet rs = ps.executeQuery()) {

                    if (!rs.next() ||
                            !"OCUPADO".equalsIgnoreCase(
                                    rs.getString("estado"))) {

                        con.rollback();
                        return false;
                    }
                }
            }

            // 3. CANCELAR LA CITA

            String sqlCancelar =
                    "UPDATE CITA " +
                            "SET estado = 'CANCELADA' " +
                            "WHERE id_cita = ? " +
                            "AND id_horario = ? " +
                            "AND estado IN ('PENDIENTE', 'CONFIRMADA')";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlCancelar)) {

                ps.setInt(1, idCita);
                ps.setInt(2, idHorario);

                if (ps.executeUpdate() != 1) {
                    con.rollback();
                    return false;
                }
            }

            // 4. LIBERAR EL HORARIO SOLO SI NO EXISTE
            // OTRA CITA PENDIENTE O CONFIRMADA

            String sqlLiberar =
                    "UPDATE HORARIO h " +
                            "SET estado = 'DISPONIBLE' " +
                            "WHERE h.id_horario = ? " +
                            "AND h.estado = 'OCUPADO' " +
                            "AND NOT EXISTS (" +
                            "    SELECT 1 FROM CITA c " +
                            "    WHERE c.id_horario = h.id_horario " +
                            "    AND c.estado IN ('PENDIENTE', 'CONFIRMADA')" +
                            ")";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlLiberar)) {

                ps.setInt(1, idHorario);
                ps.executeUpdate();
            }

            // 5. CONFIRMAR TRANSACCION

            con.commit();

            return true;

        } catch (SQLException e) {

            if (con != null) {
                try {
                    con.rollback();
                } catch (SQLException ex) {
                    System.err.println(
                            "Error al revertir cancelacion: "
                                    + ex.getMessage()
                    );
                }
            }

            System.err.println("Error al cancelar cita: "
                    + e.getMessage());

            e.printStackTrace();

            return false;

        } finally {
            cerrarConexion(con, autoCommitOriginal);
        }
    }

    // =========================================================
    // OBTENER CITA POR ID
    // =========================================================

    public Cita obtenerCitaPorId(int idCita) {

        if (idCita <= 0) {
            return null;
        }

        String sql =
                "SELECT " +
                        "c.id_cita, " +
                        "c.id_paciente, " +
                        "c.motivo_consulta, " +
                        "c.estado, " +
                        "TIMESTAMP(h.fecha, h.hora_inicio) AS fecha_hora, " +
                        "uPsi.nombres AS nombre_psicologo, " +
                        "uPsi.apellidos AS apellido_psicologo, " +
                        "uPac.nombres AS nombre_paciente, " +
                        "uPac.apellidos AS apellido_paciente " +
                        "FROM CITA c " +
                        "INNER JOIN HORARIO h ON c.id_horario = h.id_horario " +
                        "INNER JOIN PSICOLOGO p ON h.id_psicologo = p.id_psicologo " +
                        "INNER JOIN USUARIO uPsi ON p.id_usuario = uPsi.id_usuario " +
                        "INNER JOIN PACIENTE pa ON c.id_paciente = pa.id_paciente " +
                        "INNER JOIN USUARIO uPac ON pa.id_usuario = uPac.id_usuario " +
                        "WHERE c.id_cita = ?";

        try (Connection con = ConexionBD.getConexion()) {

            if (con == null) {
                return null;
            }

            try (PreparedStatement ps = con.prepareStatement(sql)) {

                ps.setInt(1, idCita);

                try (ResultSet rs = ps.executeQuery()) {

                    if (rs.next()) {
                        return mapearCita(rs);
                    }
                }
            }

        } catch (SQLException e) {
            System.err.println("Error al obtener cita: "
                    + e.getMessage());
            e.printStackTrace();
        }

        return null;
    }

    // =========================================================
    // OBTENER CITAS DEL PACIENTE POR ID DE USUARIO
    // =========================================================

    public List<Cita> obtenerCitasPorUsuario(int idUsuario) {

        List<Cita> lista = new ArrayList<>();

        if (idUsuario <= 0) {
            return lista;
        }

        String sql =
                "SELECT " +
                        "c.id_cita, " +
                        "c.id_paciente, " +
                        "c.motivo_consulta, " +
                        "c.estado, " +
                        "TIMESTAMP(h.fecha, h.hora_inicio) AS fecha_hora, " +
                        "uPsi.nombres AS nombre_psicologo, " +
                        "uPsi.apellidos AS apellido_psicologo, " +
                        "uPac.nombres AS nombre_paciente, " +
                        "uPac.apellidos AS apellido_paciente " +
                        "FROM CITA c " +
                        "INNER JOIN HORARIO h ON c.id_horario = h.id_horario " +
                        "INNER JOIN PSICOLOGO p ON h.id_psicologo = p.id_psicologo " +
                        "INNER JOIN USUARIO uPsi ON p.id_usuario = uPsi.id_usuario " +
                        "INNER JOIN PACIENTE pa ON c.id_paciente = pa.id_paciente " +
                        "INNER JOIN USUARIO uPac ON pa.id_usuario = uPac.id_usuario " +
                        "WHERE pa.id_usuario = ? " +
                        "ORDER BY h.fecha DESC, h.hora_inicio DESC";

        try (Connection con = ConexionBD.getConexion()) {

            if (con == null) {
                return lista;
            }

            try (PreparedStatement ps = con.prepareStatement(sql)) {

                ps.setInt(1, idUsuario);

                try (ResultSet rs = ps.executeQuery()) {

                    while (rs.next()) {
                        lista.add(mapearCita(rs));
                    }
                }
            }

        } catch (SQLException e) {
            System.err.println("Error al obtener citas del paciente: "
                    + e.getMessage());
            e.printStackTrace();
        }

        return lista;
    }

    // =========================================================
    // OBTENER CITAS DEL PSICOLOGO POR ID DE USUARIO
    // =========================================================

    public List<Cita> obtenerCitasPorPsicologo(int idUsuario) {

        List<Cita> lista = new ArrayList<>();

        if (idUsuario <= 0) {
            return lista;
        }

        String sql =
                "SELECT " +
                        "c.id_cita, " +
                        "c.id_paciente, " +
                        "c.motivo_consulta, " +
                        "c.estado, " +
                        "TIMESTAMP(h.fecha, h.hora_inicio) AS fecha_hora, " +
                        "uPsi.nombres AS nombre_psicologo, " +
                        "uPsi.apellidos AS apellido_psicologo, " +
                        "uPac.nombres AS nombre_paciente, " +
                        "uPac.apellidos AS apellido_paciente " +
                        "FROM CITA c " +
                        "INNER JOIN HORARIO h ON c.id_horario = h.id_horario " +
                        "INNER JOIN PSICOLOGO p ON h.id_psicologo = p.id_psicologo " +
                        "INNER JOIN USUARIO uPsi ON p.id_usuario = uPsi.id_usuario " +
                        "INNER JOIN PACIENTE pa ON c.id_paciente = pa.id_paciente " +
                        "INNER JOIN USUARIO uPac ON pa.id_usuario = uPac.id_usuario " +
                        "WHERE p.id_usuario = ? " +
                        "ORDER BY h.fecha DESC, h.hora_inicio DESC";

        try (Connection con = ConexionBD.getConexion()) {

            if (con == null) {
                return lista;
            }

            try (PreparedStatement ps = con.prepareStatement(sql)) {

                ps.setInt(1, idUsuario);

                try (ResultSet rs = ps.executeQuery()) {

                    while (rs.next()) {
                        lista.add(mapearCita(rs));
                    }
                }
            }

        } catch (SQLException e) {
            System.err.println("Error al obtener citas del psicólogo: "
                    + e.getMessage());
            e.printStackTrace();
        }

        return lista;
    }

    // =========================================================
    // MAPEAR RESULTADO SQL A OBJETO CITA
    // =========================================================

    private Cita mapearCita(ResultSet rs) throws SQLException {

        Cita c = new Cita();

        c.setIdCita(rs.getInt("id_cita"));
        c.setIdPaciente(rs.getInt("id_paciente"));
        c.setMotivo(rs.getString("motivo_consulta"));
        c.setEstado(rs.getString("estado"));

        Timestamp fechaHora = rs.getTimestamp("fecha_hora");
        c.setFechaHora(fechaHora);

        c.setNombrePsicologo(
                rs.getString("nombre_psicologo")
        );

        c.setApellidoPsicologo(
                rs.getString("apellido_psicologo")
        );

        c.setNombrePaciente(
                rs.getString("nombre_paciente")
        );

        c.setApellidoPaciente(
                rs.getString("apellido_paciente")
        );

        return c;
    }

    // =========================================================
    // CERRAR CONEXION Y RESTAURAR AUTOCOMMIT
    // =========================================================

    private void cerrarConexion(
            Connection con,
            Boolean autoCommitOriginal) {

        if (con == null) {
            return;
        }

        try {

            if (autoCommitOriginal != null) {
                con.setAutoCommit(autoCommitOriginal);
            }

        } catch (SQLException e) {

            System.err.println(
                    "Error al restaurar AutoCommit: "
                            + e.getMessage()
            );

        } finally {

            try {
                con.close();

            } catch (SQLException e) {

                System.err.println(
                        "Error al cerrar conexion: "
                                + e.getMessage()
                );
            }
        }
    }
}
