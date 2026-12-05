
package com.orientapsi.dao;

import com.orientapsi.config.ConexionBD;

import org.mindrot.jbcrypt.BCrypt;

import java.nio.charset.StandardCharsets;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class PsicologoDAO {

    // =========================================================
    // REGISTRAR PSICOLOGO
    // =========================================================

    public String registrarPsicologo(
            String nombres,
            String apellidos,
            String correo,
            String clave,
            String colegiatura,
            int experiencia,
            String presentacion,
            String modalidad) {

        // 1. VALIDAR CAMPOS

        if (nombres == null || nombres.trim().isEmpty()
                || apellidos == null || apellidos.trim().isEmpty()
                || correo == null || correo.trim().isEmpty()
                || clave == null || clave.isEmpty()
                || colegiatura == null || colegiatura.trim().isEmpty()
                || presentacion == null || presentacion.trim().isEmpty()
                || modalidad == null || modalidad.trim().isEmpty()) {

            return "campos";
        }

        // 2. NORMALIZAR DATOS

        String nombresLimpios = nombres.trim();
        String apellidosLimpios = apellidos.trim();
        String correoLimpio = correo.trim().toLowerCase();
        String colegiaturaLimpia = colegiatura.trim();
        String presentacionLimpia = presentacion.trim();
        String modalidadLimpia = modalidad.trim().toUpperCase();

        // 3. VALIDAR LONGITUDES

        if (nombresLimpios.length() > 100
                || apellidosLimpios.length() > 100
                || correoLimpio.length() > 254
                || colegiaturaLimpia.length() > 50
                || presentacionLimpia.length() > 1000) {

            return "campos";
        }

        // 4. VALIDAR CORREO

        if (!esCorreoValido(correoLimpio)) {
            return "correo";
        }

        // 5. VALIDAR CONTRASEÑA

        if (clave.length() < 6) {
            return "clave";
        }

        // BCrypt utiliza como máximo 72 bytes de contraseña.

        if (clave.getBytes(StandardCharsets.UTF_8).length > 72) {
            return "clave";
        }

        // 6. VALIDAR EXPERIENCIA

        if (experiencia < 0 || experiencia > 70) {
            return "experiencia";
        }

        // 7. VALIDAR MODALIDAD

        if (!modalidadLimpia.equals("VIRTUAL")
                && !modalidadLimpia.equals("PRESENCIAL")
                && !modalidadLimpia.equals("AMBAS")) {

            return "modalidad";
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
            // 8. VALIDAR CORREO DUPLICADO
            // =================================================

            String sqlCorreo =
                    "SELECT id_usuario " +
                            "FROM USUARIO " +
                            "WHERE LOWER(TRIM(correo)) = ?";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlCorreo)) {

                ps.setString(1, correoLimpio);

                try (ResultSet rs = ps.executeQuery()) {

                    if (rs.next()) {

                        con.rollback();

                        return "duplicado";
                    }
                }
            }

            // =================================================
            // 9. VALIDAR COLEGIATURA DUPLICADA
            // =================================================

            String sqlColegiatura =
                    "SELECT id_psicologo " +
                            "FROM PSICOLOGO " +
                            "WHERE numero_colegiatura = ?";

            try (PreparedStatement ps =
                         con.prepareStatement(sqlColegiatura)) {

                ps.setString(1, colegiaturaLimpia);

                try (ResultSet rs = ps.executeQuery()) {

                    if (rs.next()) {

                        con.rollback();

                        return "duplicado";
                    }
                }
            }

            // =================================================
            // 10. CIFRAR CONTRASEÑA CON BCRYPT
            // =================================================

            String claveHash = BCrypt.hashpw(
                    clave,
                    BCrypt.gensalt(12)
            );

            // =================================================
            // 11. REGISTRAR USUARIO
            // =================================================

            String sqlUsuario =
                    "INSERT INTO USUARIO " +
                            "(id_rol, nombres, apellidos, correo, clave_hash, estado) " +
                            "VALUES (2, ?, ?, ?, ?, 'ACTIVO')";

            int idUsuario;

            try (PreparedStatement psUsuario =
                         con.prepareStatement(
                                 sqlUsuario,
                                 Statement.RETURN_GENERATED_KEYS
                         )) {

                psUsuario.setString(1, nombresLimpios);
                psUsuario.setString(2, apellidosLimpios);
                psUsuario.setString(3, correoLimpio);
                psUsuario.setString(4, claveHash);

                int filas = psUsuario.executeUpdate();

                if (filas != 1) {

                    con.rollback();

                    return "error";
                }

                // OBTENER ID GENERADO

                try (ResultSet rs =
                             psUsuario.getGeneratedKeys()) {

                    if (!rs.next()) {

                        con.rollback();

                        return "error";
                    }

                    idUsuario = rs.getInt(1);
                }
            }

            // =================================================
            // 12. REGISTRAR PERFIL DE PSICOLOGO
            // =================================================

            String sqlPsicologo =
                    "INSERT INTO PSICOLOGO " +
                            "(id_usuario, numero_colegiatura, presentacion, " +
                            "modalidad, anios_experiencia, estado) " +
                            "VALUES (?, ?, ?, ?, ?, 'ACTIVO')";

            try (PreparedStatement psPsicologo =
                         con.prepareStatement(sqlPsicologo)) {

                psPsicologo.setInt(1, idUsuario);
                psPsicologo.setString(2, colegiaturaLimpia);
                psPsicologo.setString(3, presentacionLimpia);
                psPsicologo.setString(4, modalidadLimpia);
                psPsicologo.setInt(5, experiencia);

                int filasPsicologo =
                        psPsicologo.executeUpdate();

                if (filasPsicologo != 1) {

                    con.rollback();

                    return "error";
                }
            }

            // =================================================
            // 13. CONFIRMAR TRANSACCION
            // =================================================

            con.commit();

            return "success";

        } catch (SQLException e) {

            // REVERTIR TRANSACCION

            if (con != null) {

                try {
                    con.rollback();

                } catch (SQLException ex) {

                    System.err.println(
                            "Error al revertir registro: "
                                    + ex.getMessage()
                    );
                }
            }

            System.err.println(
                    "Error al registrar psicologo: "
                            + e.getMessage()
            );

            e.printStackTrace();

            // ERROR DE REGISTRO DUPLICADO EN MYSQL

            if (e.getErrorCode() == 1062
                    || "23000".equals(e.getSQLState())) {

                return "duplicado";
            }

            return "error";

        } catch (IllegalArgumentException e) {

            if (con != null) {

                try {
                    con.rollback();

                } catch (SQLException ex) {
                    ex.printStackTrace();
                }
            }

            System.err.println(
                    "Error al cifrar contraseña: "
                            + e.getMessage()
            );

            return "error";

        } finally {

            // RESTAURAR CONFIGURACION DE CONEXION

            if (con != null) {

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
                                "Error al cerrar conexión: "
                                        + e.getMessage()
                        );
                    }
                }
            }
        }
    }


    // =========================================================
    // OBTENER ID DEL PSICOLOGO POR ID DE USUARIO
    // =========================================================

    public int obtenerIdPsicologoPorUsuario(int idUsuario) {

        if (idUsuario <= 0) {
            return -1;
        }

        String sql =
                "SELECT id_psicologo " +
                        "FROM PSICOLOGO " +
                        "WHERE id_usuario = ?";

        try (Connection con = ConexionBD.getConexion()) {

            if (con == null) {
                return -1;
            }

            try (PreparedStatement ps =
                         con.prepareStatement(sql)) {

                ps.setInt(1, idUsuario);

                try (ResultSet rs = ps.executeQuery()) {

                    if (rs.next()) {

                        return rs.getInt("id_psicologo");
                    }
                }
            }

        } catch (SQLException e) {

            System.err.println(
                    "Error al obtener id_psicologo: "
                            + e.getMessage()
            );

            e.printStackTrace();
        }

        return -1;
    }


    // =========================================================
    // VALIDAR CORREO ELECTRONICO
    // =========================================================

    private boolean esCorreoValido(String correo) {

        if (correo == null || correo.isEmpty()
                || correo.length() > 254) {

            return false;
        }

        return correo.matches(
                "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+"
                        + "@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}"
                        + "[A-Za-z0-9])?"
                        + "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}"
                        + "[A-Za-z0-9])?)+$"
        );
    }

}
