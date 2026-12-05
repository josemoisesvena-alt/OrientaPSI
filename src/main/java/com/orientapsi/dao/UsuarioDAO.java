
package com.orientapsi.dao;

import com.orientapsi.config.ConexionBD;
import com.orientapsi.model.Usuario;

import org.mindrot.jbcrypt.BCrypt;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class UsuarioDAO {

    // =========================================================
    // VALIDAR LOGIN
    // =========================================================

    public Usuario validarLogin(String correo, String clave) {

        if (correo == null || correo.trim().isEmpty()
                || clave == null || clave.isEmpty()) {
            return null;
        }

        String correoNormalizado =
                correo.trim().toLowerCase();

        String sql =
                "SELECT id_usuario, id_rol, nombres, apellidos, " +
                        "correo, clave_hash, estado " +
                        "FROM USUARIO " +
                        "WHERE LOWER(TRIM(correo)) = ? " +
                        "AND estado = 'ACTIVO'";

        try (Connection con = ConexionBD.getConexion()) {

            if (con == null) {
                return null;
            }

            try (PreparedStatement ps =
                         con.prepareStatement(sql)) {

                ps.setString(1, correoNormalizado);

                try (ResultSet rs = ps.executeQuery()) {

                    if (!rs.next()) {
                        return null;
                    }

                    int idUsuario =
                            rs.getInt("id_usuario");

                    int idRol =
                            rs.getInt("id_rol");

                    String nombres =
                            rs.getString("nombres");

                    String apellidos =
                            rs.getString("apellidos");

                    String correoBD =
                            rs.getString("correo");

                    String claveGuardada =
                            rs.getString("clave_hash");

                    String estado =
                            rs.getString("estado");

                    // VALIDAR ROL

                    if (idRol != 1 && idRol != 2 && idRol != 3) {
                        return null;
                    }

                    // VALIDAR ESTADO

                    if (!"ACTIVO".equalsIgnoreCase(estado)) {
                        return null;
                    }

                    // VALIDAR CONTRASEÑA

                    boolean claveCorrecta = false;

                    if (claveGuardada == null
                            || claveGuardada.isEmpty()) {
                        return null;
                    }

                    if (esHashBCrypt(claveGuardada)) {

                        try {

                            claveCorrecta = BCrypt.checkpw(
                                    clave,
                                    claveGuardada
                            );

                        } catch (IllegalArgumentException e) {

                            claveCorrecta = false;
                        }

                    } else {

                        // MIGRACION TEMPORAL DE CONTRASEÑAS ANTIGUAS

                        claveCorrecta =
                                clave.equals(claveGuardada);

                        if (claveCorrecta) {

                            actualizarClaveABCrypt(
                                    idUsuario,
                                    claveGuardada,
                                    clave
                            );
                        }
                    }

                    if (!claveCorrecta) {
                        return null;
                    }

                    // CREAR OBJETO USUARIO

                    Usuario usuario = new Usuario();

                    usuario.setIdUsuario(idUsuario);
                    usuario.setIdRol(idRol);
                    usuario.setNombres(nombres);
                    usuario.setApellidos(apellidos);
                    usuario.setCorreo(correoBD);
                    usuario.setEstado(estado);

                    return usuario;
                }
            }

        } catch (SQLException e) {

            System.err.println(
                    "Error en UsuarioDAO.validarLogin: "
                            + e.getMessage()
            );

            e.printStackTrace();

        } catch (IllegalArgumentException e) {

            System.err.println(
                    "Error al validar contraseña: "
                            + e.getMessage()
            );
        }

        return null;
    }


    // =========================================================
    // REGISTRAR USUARIO
    // =========================================================

    public boolean registrarUsuario(Usuario u) {

        // VALIDAR OBJETO

        if (u == null) {
            return false;
        }

        // VALIDAR ROL

        if (u.getIdRol() != 1
                && u.getIdRol() != 2
                && u.getIdRol() != 3) {

            return false;
        }

        // VALIDAR NOMBRES

        if (u.getNombres() == null
                || u.getNombres().trim().isEmpty()
                || u.getApellidos() == null
                || u.getApellidos().trim().isEmpty()) {

            return false;
        }

        // VALIDAR CORREO

        if (u.getCorreo() == null
                || !esCorreoValido(u.getCorreo())) {

            return false;
        }

        String correoNormalizado =
                u.getCorreo().trim().toLowerCase();

        // VALIDAR CONTRASEÑA

        String claveOriginal = u.getClaveHash();

        if (claveOriginal == null
                || claveOriginal.isEmpty()) {

            return false;
        }

        if (claveOriginal.getBytes(StandardCharsets.UTF_8).length > 72
                && !esHashBCrypt(claveOriginal)) {

            return false;
        }

        // VALIDAR ESTADO

        if (u.getEstado() == null
                || !u.getEstado().equalsIgnoreCase("ACTIVO")
                && !u.getEstado().equalsIgnoreCase("INACTIVO")) {

            return false;
        }

        // VERIFICAR CORREO DUPLICADO

        if (existeCorreo(correoNormalizado)) {
            return false;
        }

        String sql =
                "INSERT INTO USUARIO " +
                        "(id_rol, nombres, apellidos, correo, clave_hash, estado) " +
                        "VALUES (?, ?, ?, ?, ?, ?)";

        try (Connection con = ConexionBD.getConexion()) {

            if (con == null) {
                return false;
            }

            // CIFRAR CONTRASEÑA

            String claveSegura;

            if (esHashBCrypt(claveOriginal)) {

                claveSegura = claveOriginal;

            } else {

                claveSegura = BCrypt.hashpw(
                        claveOriginal,
                        BCrypt.gensalt(12)
                );
            }

            try (PreparedStatement ps =
                         con.prepareStatement(sql)) {

                ps.setInt(1, u.getIdRol());

                ps.setString(
                        2,
                        u.getNombres().trim()
                );

                ps.setString(
                        3,
                        u.getApellidos().trim()
                );

                ps.setString(
                        4,
                        correoNormalizado
                );

                ps.setString(
                        5,
                        claveSegura
                );

                ps.setString(
                        6,
                        u.getEstado().trim().toUpperCase()
                );

                return ps.executeUpdate() == 1;
            }

        } catch (SQLException e) {

            System.err.println(
                    "Error al registrar usuario: "
                            + e.getMessage()
            );

            e.printStackTrace();

        } catch (IllegalArgumentException e) {

            System.err.println(
                    "Error al cifrar contraseña: "
                            + e.getMessage()
            );
        }

        return false;
    }


    // =========================================================
    // VERIFICAR SI EL CORREO YA EXISTE
    // =========================================================

    public boolean existeCorreo(String correo) {

        if (correo == null || correo.trim().isEmpty()) {
            return false;
        }

        String sql =
                "SELECT COUNT(*) " +
                        "FROM USUARIO " +
                        "WHERE LOWER(TRIM(correo)) = ?";

        try (Connection con = ConexionBD.getConexion()) {

            if (con == null) {
                return false;
            }

            try (PreparedStatement ps =
                         con.prepareStatement(sql)) {

                ps.setString(
                        1,
                        correo.trim().toLowerCase()
                );

                try (ResultSet rs = ps.executeQuery()) {

                    return rs.next() && rs.getInt(1) > 0;
                }
            }

        } catch (SQLException e) {

            System.err.println(
                    "Error al verificar correo: "
                            + e.getMessage()
            );

            e.printStackTrace();
        }

        return false;
    }


    // =========================================================
    // ACTUALIZAR CONTRASEÑA ANTIGUA A BCRYPT
    // =========================================================

    private void actualizarClaveABCrypt(
            int idUsuario,
            String claveAnterior,
            String claveNueva) {

        if (idUsuario <= 0
                || claveAnterior == null
                || claveNueva == null) {

            return;
        }

        try {

            String nuevaClave =
                    BCrypt.hashpw(
                            claveNueva,
                            BCrypt.gensalt(12)
                    );

            String sql =
                    "UPDATE USUARIO " +
                            "SET clave_hash = ? " +
                            "WHERE id_usuario = ? " +
                            "AND clave_hash = ?";

            try (Connection con = ConexionBD.getConexion()) {

                if (con == null) {
                    return;
                }

                try (PreparedStatement ps =
                             con.prepareStatement(sql)) {

                    ps.setString(1, nuevaClave);
                    ps.setInt(2, idUsuario);
                    ps.setString(3, claveAnterior);

                    ps.executeUpdate();
                }
            }

        } catch (SQLException e) {

            System.err.println(
                    "Error al actualizar contraseña a BCrypt: "
                            + e.getMessage()
            );

            e.printStackTrace();

        } catch (IllegalArgumentException e) {

            System.err.println(
                    "Error al generar hash BCrypt: "
                            + e.getMessage()
            );
        }
    }


    // =========================================================
    // VERIFICAR SI UNA CONTRASEÑA ES BCRYPT
    // =========================================================

    private boolean esHashBCrypt(String clave) {

        if (clave == null) {
            return false;
        }

        return clave.matches(
                "^\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}$"
        );
    }


    // =========================================================
    // VALIDAR FORMATO DE CORREO
    // =========================================================

    private boolean esCorreoValido(String correo) {

        if (correo == null) {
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

}
