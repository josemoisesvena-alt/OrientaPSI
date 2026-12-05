
package com.orientapsi.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ConexionBD {

    private static final Logger LOGGER =
            Logger.getLogger(ConexionBD.class.getName());

    // CONFIGURACION DE BASE DE DATOS
    private static final String URL =
            System.getenv().getOrDefault(
                    "ORIENTAPSI_DB_URL",
                    "jdbc:mysql://localhost:3306/orientapsi_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
            );

    private static final String USER =
            System.getenv("ORIENTAPSI_DB_USER");

    private static final String PASSWORD =
            System.getenv("ORIENTAPSI_DB_PASSWORD");

    // CONSTRUCTOR PRIVADO
    private ConexionBD() {
    }

    // OBTENER CONEXION
    public static Connection getConexion() {

        if (USER == null || USER.isBlank()
                || PASSWORD == null || PASSWORD.isBlank()) {

            LOGGER.severe(
                    "No se configuraron las credenciales de MySQL."
            );

            return null;
        }

        try {

            // CARGAR DRIVER MYSQL
            Class.forName("com.mysql.cj.jdbc.Driver");

            // ESTABLECER CONEXION
            Connection conexion = DriverManager.getConnection(
                    URL,
                    USER,
                    PASSWORD
            );

            LOGGER.info(
                    "Conexion exitosa a la base de datos."
            );

            return conexion;

        } catch (ClassNotFoundException e) {

            LOGGER.log(
                    Level.SEVERE,
                    "No se encontro el controlador JDBC de MySQL.",
                    e
            );

        } catch (SQLException e) {

            LOGGER.log(
                    Level.SEVERE,
                    "Error al establecer conexion con MySQL.",
                    e
            );
        }

        return null;
    }
}
