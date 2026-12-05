
package com.orientapsi.dao;

import com.orientapsi.config.ConexionBD;

import org.mindrot.jbcrypt.BCrypt;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

public class PacienteDAO {

    // =========================================================
    // REGISTRAR PACIENTE
    // =========================================================

    public boolean registrarPaciente(
            String nombres,
            String apellidos,
            String correo,
            String clave,
            String fechaNacimiento) {

        if (!datosValidos(nombres, apellidos, correo, clave)
                || !fechaValida(fechaNacimiento)
                || !claveValida(clave)) {

            return false;
        }

        String correoNormalizado =
                correo.trim().toLowerCase();

        Connection con = null;
        Boolean autoCommitOriginal = null;

        try {

            con = ConexionBD.getConexion();

            if (con == null) {
                return false;
            }

            autoCommitOriginal = con.getAutoCommit();
            con.setAutoCommit(false);

            // 1. VERIFICAR CORREO DUPLICADO

            if (existeCorreo(con, correoNormalizado)) {
                con.rollback();
                return false;
            }

            // 2. CIFRAR CONTRASEÑA

            String claveHash = BCrypt.hashpw(
                    clave,
                    BCrypt.gensalt(12)
            );

            // 3. REGISTRAR USUARIO

            String sqlUsuario =
                    "INSERT INTO USUARIO " +
                            "(id_rol, nombres, apellidos, correo, clave_hash, estado) " +
                            "VALUES (3, ?, ?, ?, ?, 'ACTIVO')";

            int idUsuario;

            try (PreparedStatement ps = con.prepareStatement(
                    sqlUsuario,
                    Statement.RETURN_GENERATED_KEYS)) {

                ps.setString(1, nombres.trim());
                ps.setString(2, apellidos.trim());
                ps.setString(3, correoNormalizado);
                ps.setString(4, claveHash);

                if (ps.executeUpdate() != 1) {
                    con.rollback();
                    return false;
                }

                try (ResultSet rs = ps.getGeneratedKeys()) {

                    if (!rs.next()) {
                        con.rollback();
                        return false;
                    }

                    idUsuario = rs.getInt(1);
                }
            }

            // 4. REGISTRAR PACIENTE

            String sqlPaciente =
                    "INSERT INTO PACIENTE " +
                            "(id_usuario, fecha_nacimiento, estado) " +
                            "VALUES (?, ?, 'ACTIVO')";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlPaciente)) {

                ps.setInt(1, idUsuario);

                ps.setDate(
                        2,
                        java.sql.Date.valueOf(
                                LocalDate.parse(fechaNacimiento.trim())
                        )
                );

                if (ps.executeUpdate() != 1) {
                    con.rollback();
                    return false;
                }
            }

            // 5. CONFIRMAR TRANSACCION

            con.commit();

            return true;

        } catch (SQLException | RuntimeException e) {

            rollbackSeguro(con);

            System.err.println(
                    "Error al registrar paciente: "
                            + e.getMessage()
            );

            if (e instanceof SQLException) {

                SQLException sqlError = (SQLException) e;

                if (sqlError.getErrorCode() == 1062) {
                    return false;
                }
            }

            return false;

        } finally {

            cerrarConexion(con, autoCommitOriginal);
        }
    }


    // =========================================================
    // RESERVAR CITA
    // TRANSACCION SEGURA
    // =========================================================

    public String reservarCita(
            int idUsuario,
            int idHorario,
            String motivo) {

        if (idUsuario <= 0
                || idHorario <= 0
                || motivo == null
                || motivo.trim().isEmpty()
                || motivo.trim().length() > 500) {

            return "error";
        }

        Connection con = null;
        Boolean autoCommitOriginal = null;

        try {

            con = ConexionBD.getConexion();

            if (con == null) {
                return "error";
            }

            autoCommitOriginal = con.getAutoCommit();
            con.setAutoCommit(false);

            // =================================================
            // 1. VERIFICAR PACIENTE ACTIVO
            // =================================================

            int idPaciente = -1;

            String sqlPaciente =
                    "SELECT id_paciente " +
                            "FROM PACIENTE " +
                            "WHERE id_usuario = ? " +
                            "AND estado = 'ACTIVO'";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlPaciente)) {

                ps.setInt(1, idUsuario);

                try (ResultSet rs = ps.executeQuery()) {

                    if (rs.next()) {
                        idPaciente = rs.getInt("id_paciente");
                    }
                }
            }

            if (idPaciente <= 0) {
                con.rollback();
                return "error";
            }

            // =================================================
            // 2. BLOQUEAR HORARIO
            // =================================================

            String estadoHorario;
            boolean fechaValida;

            String sqlHorario =
                    "SELECT estado, " +
                            "(TIMESTAMP(fecha, hora_inicio) > NOW()) " +
                            "AS fecha_valida " +
                            "FROM HORARIO " +
                            "WHERE id_horario = ? " +
                            "FOR UPDATE";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlHorario)) {

                ps.setInt(1, idHorario);

                try (ResultSet rs = ps.executeQuery()) {

                    if (!rs.next()) {
                        con.rollback();
                        return "error";
                    }

                    estadoHorario = rs.getString("estado");
                    fechaValida = rs.getBoolean("fecha_valida");
                }
            }

            // =================================================
            // 3. VALIDAR DISPONIBILIDAD
            // =================================================

            if (!"DISPONIBLE".equalsIgnoreCase(estadoHorario)) {
                con.rollback();
                return "ocupado";
            }

            if (!fechaValida) {
                con.rollback();
                return "ocupado";
            }

            // =================================================
            // 4. ACTUALIZAR HORARIO
            // =================================================

            String sqlActualizarHorario =
                    "UPDATE HORARIO " +
                            "SET estado = 'OCUPADO' " +
                            "WHERE id_horario = ? " +
                            "AND estado = 'DISPONIBLE'";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlActualizarHorario)) {

                ps.setInt(1, idHorario);

                if (ps.executeUpdate() != 1) {
                    con.rollback();
                    return "ocupado";
                }
            }

            // =================================================
            // 5. REGISTRAR CITA
            // =================================================

            String sqlCita =
                    "INSERT INTO CITA " +
                            "(id_paciente, id_horario, motivo_consulta, estado) " +
                            "VALUES (?, ?, ?, 'PENDIENTE')";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlCita)) {

                ps.setInt(1, idPaciente);
                ps.setInt(2, idHorario);
                ps.setString(3, motivo.trim());

                if (ps.executeUpdate() != 1) {
                    con.rollback();
                    return "error";
                }
            }

            // =================================================
            // 6. CONFIRMAR RESERVA
            // =================================================

            con.commit();

            System.out.println(
                    "RESERVA REGISTRADA CORRECTAMENTE"
            );

            return "success";

        } catch (SQLException | RuntimeException e) {

            rollbackSeguro(con);

            System.err.println(
                    "ERROR AL RESERVAR CITA: "
                            + e.getMessage()
            );

            if (e instanceof SQLException) {

                SQLException sqlError = (SQLException) e;

                System.err.println(
                        "Codigo MySQL: "
                                + sqlError.getErrorCode()
                );

                System.err.println(
                        "SQL State: "
                                + sqlError.getSQLState()
                );
            }

            return "error";

        } finally {

            cerrarConexion(con, autoCommitOriginal);
        }
    }


    // =========================================================
    // REGISTRAR PACIENTE DESDE ADMINISTRADOR
    // =========================================================

    public String registrarPacienteAdmin(
            String nombres,
            String apellidos,
            String correo,
            String clave,
            LocalDate fechaNacimiento) {

        if (!datosValidos(nombres, apellidos, correo, clave)
                || !claveValida(clave)
                || fechaNacimiento == null
                || fechaNacimiento.isAfter(LocalDate.now())) {

            return "error";
        }

        String correoNormalizado =
                correo.trim().toLowerCase();

        Connection con = null;
        Boolean autoCommitOriginal = null;

        try {

            con = ConexionBD.getConexion();

            if (con == null) {
                return "error";
            }

            autoCommitOriginal = con.getAutoCommit();
            con.setAutoCommit(false);

            // =================================================
            // 1. VERIFICAR CORREO DUPLICADO
            // =================================================

            if (existeCorreo(con, correoNormalizado)) {
                con.rollback();
                return "duplicado";
            }

            // =================================================
            // 2. CIFRAR CONTRASEÑA
            // =================================================

            String claveHash = BCrypt.hashpw(
                    clave,
                    BCrypt.gensalt(12)
            );

            // =================================================
            // 3. REGISTRAR USUARIO
            // =================================================

            String sqlUsuario =
                    "INSERT INTO USUARIO " +
                            "(id_rol, nombres, apellidos, correo, clave_hash, estado, fecha_registro) " +
                            "VALUES (3, ?, ?, ?, ?, 'ACTIVO', NOW())";

            int idUsuario;

            try (PreparedStatement ps = con.prepareStatement(
                    sqlUsuario,
                    Statement.RETURN_GENERATED_KEYS)) {

                ps.setString(1, nombres.trim());
                ps.setString(2, apellidos.trim());
                ps.setString(3, correoNormalizado);
                ps.setString(4, claveHash);

                if (ps.executeUpdate() != 1) {
                    con.rollback();
                    return "error";
                }

                try (ResultSet rs = ps.getGeneratedKeys()) {

                    if (!rs.next()) {
                        con.rollback();
                        return "error";
                    }

                    idUsuario = rs.getInt(1);
                }
            }

            // =================================================
            // 4. REGISTRAR PACIENTE
            // =================================================

            String sqlPaciente =
                    "INSERT INTO PACIENTE " +
                            "(id_usuario, fecha_nacimiento, estado) " +
                            "VALUES (?, ?, 'ACTIVO')";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlPaciente)) {

                ps.setInt(1, idUsuario);

                ps.setDate(
                        2,
                        java.sql.Date.valueOf(fechaNacimiento)
                );

                if (ps.executeUpdate() != 1) {
                    con.rollback();
                    return "error";
                }
            }

            // =================================================
            // 5. CONFIRMAR TRANSACCION
            // =================================================

            con.commit();

            return "success";

        } catch (SQLException | RuntimeException e) {

            rollbackSeguro(con);

            System.err.println(
                    "Error al registrar paciente desde administrador: "
                            + e.getMessage()
            );

            if (e instanceof SQLException) {

                SQLException sqlError = (SQLException) e;

                if (sqlError.getErrorCode() == 1062) {
                    return "duplicado";
                }
            }

            return "error";

        } finally {

            cerrarConexion(con, autoCommitOriginal);
        }
    }


    // =========================================================
    // VERIFICAR CORREO DUPLICADO
    // =========================================================

    private boolean existeCorreo(
            Connection con,
            String correo) throws SQLException {

        String sql =
                "SELECT id_usuario " +
                        "FROM USUARIO " +
                        "WHERE LOWER(TRIM(correo)) = ?";

        try (PreparedStatement ps =
                     con.prepareStatement(sql)) {

            ps.setString(1, correo);

            try (ResultSet rs = ps.executeQuery()) {

                return rs.next();
            }
        }
    }


    // =========================================================
    // VALIDAR DATOS GENERALES
    // =========================================================

    private boolean datosValidos(
            String nombres,
            String apellidos,
            String correo,
            String clave) {

        if (nombres == null || nombres.trim().isEmpty()
                || apellidos == null || apellidos.trim().isEmpty()
                || correo == null || correo.trim().isEmpty()
                || clave == null || clave.isEmpty()) {

            return false;
        }

        if (nombres.trim().length() > 100
                || apellidos.trim().length() > 100
                || correo.trim().length() > 254) {

            return false;
        }

        return correoValido(correo);
    }


    // =========================================================
    // VALIDAR CORREO
    // =========================================================

    private boolean correoValido(String correo) {

        if (correo == null || correo.trim().isEmpty()) {
            return false;
        }

        String valor = correo.trim();

        return valor.length() <= 254
                && valor.matches(
                "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+"
                        + "@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}"
                        + "[A-Za-z0-9])?"
                        + "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}"
                        + "[A-Za-z0-9])?)+$"
        );
    }


    // =========================================================
    // VALIDAR CONTRASEÑA
    // =========================================================

    private boolean claveValida(String clave) {

        if (clave == null || clave.length() < 6) {
            return false;
        }

        return clave.getBytes(StandardCharsets.UTF_8).length <= 72;
    }


    // =========================================================
    // VALIDAR FECHA DE NACIMIENTO
    // =========================================================

    private boolean fechaValida(String fecha) {

        if (fecha == null || fecha.trim().isEmpty()) {
            return false;
        }

        try {

            LocalDate fechaNacimiento =
                    LocalDate.parse(fecha.trim());

            return !fechaNacimiento.isAfter(LocalDate.now());

        } catch (DateTimeParseException e) {

            return false;
        }
    }


    // =========================================================
    // EJECUTAR ROLLBACK DE FORMA SEGURA
    // =========================================================

    private void rollbackSeguro(Connection con) {

        if (con == null) {
            return;
        }

        try {

            con.rollback();

        } catch (SQLException e) {

            System.err.println(
                    "Error al ejecutar rollback: "
                            + e.getMessage()
            );
        }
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
